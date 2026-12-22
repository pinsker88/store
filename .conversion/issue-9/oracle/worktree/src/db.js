import { readFile } from 'node:fs/promises';
import pg from 'pg';

// bigint columns hold ids, counts and cents, which all fit in a JS number.
pg.types.setTypeParser(pg.types.builtins.INT8, Number);

const toCamel = (s) => s.replace(/_([a-z])/g, (_, c) => c.toUpperCase());
const toSnake = (s) => s.replace(/[A-Z]/g, (c) => `_${c.toLowerCase()}`);
const camelRow = (row) => Object.fromEntries(Object.entries(row).map(([k, v]) => [toCamel(k), v]));

// Queries on a pool or on one transaction's client. Rows come back in camelCase.
function queries(client) {
  const many = async (sql, params) => (await client.query(sql, params)).rows.map(camelRow);
  const one = async (sql, params) => (await many(sql, params))[0];
  return {
    many,
    one,
    insert: (table, data, columns = '*') => {
      const keys = Object.keys(data);
      return one(
        `insert into ${table} (${keys.map(toSnake)}) values (${keys.map((_, i) => `$${i + 1}`)}) returning ${columns}`,
        Object.values(data),
      );
    },
    update: (table, id, data, columns = '*') => one(
      `update ${table} set ${Object.keys(data).map((k, i) => `${toSnake(k)} = $${i + 2}`)} where id = $1 returning ${columns}`,
      [id, ...Object.values(data)],
    ),
  };
}

export function createDb(options = {}) {
  const pool = new pg.Pool({
    connectionString: process.env.DATABASE_URL || 'postgres://store:store@localhost:5432/store',
    ...options,
  });
  pool.on('error', (err) => console.error('Idle database connection failed', err));
  return {
    ...queries(pool),
    async tx(fn) {
      const client = await pool.connect();
      let broken;
      try {
        await client.query('begin');
        const result = await fn(queries(client));
        await client.query('commit');
        return result;
      } catch (err) {
        await client.query('rollback').catch((e) => { broken = e; });
        throw err;
      } finally {
        client.release(broken);
      }
    },
    async createTables() {
      await pool.query(await readFile(new URL('./schema.sql', import.meta.url), 'utf8'));
    },
    // Deletes all data in the schema.
    async reset(schema = 'public') {
      await pool.query(`drop schema if exists ${schema} cascade; create schema ${schema}`);
      await this.createTables();
    },
    close: () => pool.end(),
  };
}
