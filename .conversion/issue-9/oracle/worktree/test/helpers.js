import { after, afterEach, beforeEach } from 'node:test';
import { createApp } from '../src/app.js';
import { createDb } from '../src/db.js';

// Each test file works in its own schema, so tests never touch the app's data.
const schema = `test_${process.pid}`;
export const db = createDb({ options: `-c search_path=${schema}` });

let server;
let base;

beforeEach(async () => {
  await db.reset(schema);
  server = createApp(db).listen(0);
  await new Promise((resolve) => server.once('listening', resolve));
  base = `http://127.0.0.1:${server.address().port}`;
});

afterEach(async () => {
  server.closeAllConnections();
  await new Promise((resolve) => server.close(resolve));
});

after(async () => {
  await db.many(`drop schema if exists ${schema} cascade`);
  await db.close();
});

export async function call(method, path, body, raw) {
  const opts = { method, headers: {} };
  if (raw !== undefined) {
    opts.body = raw;
    opts.headers['content-type'] = 'application/json';
  } else if (body !== undefined) {
    opts.body = JSON.stringify(body);
    opts.headers['content-type'] = 'application/json';
  }
  const res = await fetch(base + path, opts);
  const text = await res.text();
  return { status: res.status, body: text ? JSON.parse(text) : undefined };
}

export const mkStore = async () =>
  (await call('POST', '/stores', { name: 'Main', location: 'Town' })).body;
export const mkProduct = async (storeId, over = {}) =>
  (await call('POST', '/products', { storeId, name: 'Pen', priceCents: 150, stock: 10, ...over })).body;
export const mkBuyer = async (over = {}) =>
  (await call('POST', '/buyers', { name: 'Ann', email: 'ann@x.com', balanceCents: 1000, ...over })).body;
