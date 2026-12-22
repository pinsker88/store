import { spawn } from 'node:child_process'
import { setTimeout as delay } from 'node:timers/promises'
import { createServer } from 'node:net'
import { mkdir, readFile, writeFile } from 'node:fs/promises'
import path from 'node:path'
import { Client } from 'pg'
import { compareContracts } from '../../../.github/skills/convert/scripts/contract-diff.mjs'
import { targetDigest } from '../../../.github/skills/convert/scripts/target-digest.mjs'

const sliceDir = path.resolve('.conversion/issue-9')
const targetRoot = path.resolve('services/target/store-java')
const jar = path.join(targetRoot, 'build/libs/store-java-0.1.0.jar')
const outputDir = path.resolve(sliceDir, process.argv[2] ?? 'verify')
const setupOnly = new Set([
  'categories-013-create-synthetic-store',
  'categories-014-create-product-referencing-category',
])

async function freePort() {
  const server = createServer()
  await new Promise((resolve, reject) => {
    server.once('error', reject)
    server.listen(0, '127.0.0.1', resolve)
  })
  const address = server.address()
  if (!address || typeof address === 'string') {
    throw new Error('Unable to allocate a target replay port')
  }
  await new Promise((resolve, reject) => server.close((error) => (error ? reject(error) : resolve())))
  return address.port
}

function databaseClient() {
  const url = process.env.TEST_JDBC_URL ?? process.env.JDBC_DATABASE_URL
  if (!url) {
    throw new Error('TEST_JDBC_URL or JDBC_DATABASE_URL is required for target replay')
  }
  const parsedUrl = new URL(url.replace(/^jdbc:/, ''))
  parsedUrl.username = process.env.TEST_JDBC_USERNAME ?? process.env.JDBC_DATABASE_USERNAME ?? ''
  parsedUrl.password = process.env.TEST_JDBC_PASSWORD ?? process.env.JDBC_DATABASE_PASSWORD ?? ''
  return new Client({ connectionString: parsedUrl.toString() })
}

async function assertTargetDatabase(client) {
  const result = await client.query('select current_database() as name')
  if (result.rows[0]?.name !== 'store_java') {
    throw new Error('Refusing to reset a database other than the target scratch database')
  }
}

async function resetTargetDatabase(client) {
  await assertTargetDatabase(client)
  await client.query(
    'TRUNCATE TABLE order_items, ticket_comments, stock_movements, purchases, orders, tickets, promotions, coupons, buyers, products, stores, categories RESTART IDENTITY CASCADE',
  )
}

async function seedForeignKeyReference(client, categoryId) {
  const store = await client.query(
    'INSERT INTO stores (name, location) VALUES ($1, $2) RETURNING id',
    ['ORACLE_STORE_4b81', 'Synthetic Lab'],
  )
  await client.query(
    'INSERT INTO products (store_id, name, price_cents, stock, sku, category_id) VALUES ($1, $2, $3, $4, $5, $6)',
    [store.rows[0].id, 'ORACLE_PRODUCT_1d55', 125, 3, 'ORACLE-SKU-1d55', categoryId],
  )
}

async function waitForServer(process, port) {
  const deadline = Date.now() + 60_000
  while (Date.now() < deadline) {
    if (process.exitCode !== null) {
      throw new Error(`Target server exited before readiness with code ${process.exitCode}`)
    }
    try {
      await fetch(`http://127.0.0.1:${port}/`)
      return
    } catch {
      await delay(100)
    }
  }
  throw new Error('Target server did not become ready within 60 seconds')
}

async function performExchange(exchange, port) {
  const request = exchange.request
  const query =
    typeof request.query === 'string'
      ? request.query
      : new URLSearchParams(request.query ?? {}).toString()
  const url = `http://127.0.0.1:${port}${request.path}${query ? `?${query}` : ''}`
  const headers = new Headers(request.headers ?? {})
  let body
  if (request.body !== undefined && request.body !== null) {
    if (typeof request.body === 'string') {
      body = request.body
    } else {
      body = JSON.stringify(request.body)
    }
  }
  const response = await fetch(url, { method: request.method, headers, body })
  const text = await response.text()
  const contentType = response.headers.get('content-type') ?? ''
  let responseBody = text
  if (text !== '' && contentType.toLowerCase().includes('json')) {
    responseBody = JSON.parse(text)
  }
  return {
    id: exchange.id,
    request: exchange.request,
    response: {
      status: response.status,
      content_type: contentType,
      body: responseBody,
    },
  }
}

async function main() {
  if (!outputDir.startsWith(`${sliceDir}${path.sep}`)) {
    throw new Error('Replay evidence must be written inside the conversion slice')
  }
  await mkdir(outputDir, { recursive: true })
  const contract = JSON.parse(await readFile(path.join(sliceDir, 'oracle/contract.json'), 'utf8'))
  const scopedContract = {
    ...contract,
    exchanges: contract.exchanges.filter((exchange) => !setupOnly.has(exchange.id)),
  }
  const port = await freePort()
  const database = databaseClient()
  await database.connect()
  let server
  try {
    await resetTargetDatabase(database)
    server = spawn('java', ['-jar', jar], {
      stdio: 'ignore',
      env: { ...process.env, PORT: String(port) },
    })
    await waitForServer(server, port)

    const exchanges = []
    let conflictCategoryId
    for (const exchange of scopedContract.exchanges) {
      if (exchange.id === 'categories-015-foreign-key-delete-conflict') {
        if (conflictCategoryId === undefined) {
          throw new Error('The conflict category was not created before its foreign-key probe')
        }
        await seedForeignKeyReference(database, conflictCategoryId)
      }
      const replayed = await performExchange(exchange, port)
      exchanges.push(replayed)
      if (exchange.id === 'categories-012-create-category-used-by-product') {
        conflictCategoryId = replayed.response.body?.id
      }
    }

    const targetRecording = {
      schema: 1,
      target_digest: targetDigest(targetRoot),
      exchanges,
      volatile: scopedContract.volatile ?? [],
    }
    const result = compareContracts(scopedContract, targetRecording)
    await writeFile(
      path.join(outputDir, 'contract-in-scope.json'),
      `${JSON.stringify(scopedContract, null, 2)}\n`,
    )
    await writeFile(
      path.join(outputDir, 'recording-in-scope.json'),
      `${JSON.stringify(targetRecording, null, 2)}\n`,
    )
    await writeFile(
      path.join(outputDir, 'in-scope-result.json'),
      `${JSON.stringify(result, null, 2)}\n`,
    )
    console.log(JSON.stringify(result, null, 2))
    if (result.summary.failed > 0) {
      process.exitCode = 1
    }
  } finally {
    if (server && server.exitCode === null) {
      server.kill('SIGTERM')
      await Promise.race([
        new Promise((resolve) => server.once('exit', resolve)),
        delay(5_000),
      ])
      if (server.exitCode === null) {
        server.kill('SIGKILL')
      }
    }
    await database.end()
  }
}

await main()
