import { Client } from 'pg'

const url = process.env.TEST_JDBC_URL ?? process.env.JDBC_DATABASE_URL
if (!url) {
  throw new Error('TEST_JDBC_URL or JDBC_DATABASE_URL is required')
}

const parsedUrl = new URL(url.replace(/^jdbc:/, ''))
parsedUrl.username = process.env.TEST_JDBC_USERNAME ?? process.env.JDBC_DATABASE_USERNAME ?? ''
parsedUrl.password = process.env.TEST_JDBC_PASSWORD ?? process.env.JDBC_DATABASE_PASSWORD ?? ''
const database = new Client({ connectionString: parsedUrl.toString() })

try {
  await database.connect()
  const result = await database.query('select current_database() as name')
  if (result.rows[0]?.name !== 'store_java') {
    throw new Error('Refusing to reset a database other than the target scratch database')
  }
  await database.query(
    'TRUNCATE TABLE order_items, ticket_comments, stock_movements, purchases, orders, tickets, promotions, coupons, buyers, products, stores, categories RESTART IDENTITY CASCADE',
  )
} finally {
  await database.end()
}
