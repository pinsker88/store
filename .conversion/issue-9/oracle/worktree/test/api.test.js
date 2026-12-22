import { test } from 'node:test';
import assert from 'node:assert/strict';
import { call, mkBuyer, mkProduct, mkStore } from './helpers.js';

test('stores CRUD and listing products', async () => {
  let r = await call('POST', '/stores', { name: 'A', location: 'B' });
  assert.equal(r.status, 201);
  assert.deepEqual(r.body, { id: 1, name: 'A', location: 'B' });
  assert.equal((await call('GET', '/stores')).body.length, 1);
  assert.equal((await call('GET', '/stores/1')).status, 200);
  r = await call('PUT', '/stores/1', { name: 'C', location: 'D' });
  assert.deepEqual(r.body, { id: 1, name: 'C', location: 'D' });
  await mkProduct(1);
  r = await call('GET', '/stores/1/products');
  assert.equal(r.body.length, 1);
  assert.equal((await call('GET', '/stores/99/products')).status, 404);
  assert.equal((await call('DELETE', '/stores/1')).status, 409);
  const s2 = await call('POST', '/stores', { name: 'E', location: 'F' });
  assert.equal((await call('DELETE', `/stores/${s2.body.id}`)).status, 204);
  assert.equal((await call('GET', `/stores/${s2.body.id}`)).status, 404);
});

test('products CRUD; storeId not editable', async () => {
  const s = await mkStore();
  const p = await mkProduct(s.id);
  assert.equal(p.storeId, s.id);
  assert.equal((await call('GET', `/products/${p.id}`)).status, 200);
  assert.equal((await call('GET', '/products')).body.length, 1);
  const s2 = await call('POST', '/stores', { name: 'Z', location: 'Y' });
  const r = await call('PUT', `/products/${p.id}`, {
    storeId: s2.body.id, name: 'Pencil', priceCents: 99, stock: 3,
  });
  assert.equal(r.status, 200);
  assert.deepEqual(r.body, { ...p, name: 'Pencil', priceCents: 99, stock: 3 });
  assert.equal((await call('DELETE', `/products/${p.id}`)).status, 204);
  assert.equal((await call('GET', `/products/${p.id}`)).status, 404);
});

test('product validation: 400 for bad input, 404 for unknown store', async () => {
  const s = await mkStore();
  const good = { storeId: s.id, name: 'P', priceCents: 1, stock: 1 };
  for (const bad of [
    { ...good, name: '' },
    { ...good, priceCents: -1 },
    { ...good, priceCents: 1.5 },
    { ...good, stock: '3' },
    { ...good, storeId: undefined },
    { ...good, storeId: 'x' },
  ]) {
    assert.equal((await call('POST', '/products', bad)).status, 400, JSON.stringify(bad));
  }
  assert.equal((await call('POST', '/products', { ...good, storeId: 999 })).status, 404);
});

test('buyers CRUD, default balance, purchases listing', async () => {
  let r = await call('POST', '/buyers', { name: 'Bob', email: 'bob@x.com' });
  assert.equal(r.status, 201);
  assert.equal(r.body.balanceCents, 0);
  const id = r.body.id;
  assert.equal((await call('GET', '/buyers')).body.length, 1);
  assert.equal((await call('GET', `/buyers/${id}`)).status, 200);
  r = await call('PUT', `/buyers/${id}`, { name: 'Bobby', email: 'bob@x.com', balanceCents: 5 });
  assert.equal(r.status, 200, 'PUT with own email is not a duplicate');
  assert.deepEqual(r.body, { id, name: 'Bobby', email: 'bob@x.com', balanceCents: 5 });
  assert.deepEqual((await call('GET', `/buyers/${id}/purchases`)).body, []);
  assert.equal((await call('GET', '/buyers/99/purchases')).status, 404);
  assert.equal((await call('DELETE', `/buyers/${id}`)).status, 204);
  assert.equal((await call('GET', `/buyers/${id}`)).status, 404);
});

test('duplicate buyer email is 409, ignoring case', async () => {
  await mkBuyer({ email: 'dup@x.com' });
  let r = await call('POST', '/buyers', { name: 'B', email: 'DUP@x.com' });
  assert.equal(r.status, 409);
  const other = await mkBuyer({ email: 'other@x.com' });
  r = await call('PUT', `/buyers/${other.id}`, { name: 'B', email: 'Dup@X.com', balanceCents: 0 });
  assert.equal(r.status, 409);
});

test('successful purchase updates stock and balance', async () => {
  const s = await mkStore();
  const p = await mkProduct(s.id);
  const b = await mkBuyer();
  const r = await call('POST', '/purchases', { buyerId: b.id, productId: p.id, quantity: 3 });
  assert.equal(r.status, 201);
  assert.equal(r.body.storeId, s.id);
  assert.equal(r.body.unitPriceCents, 150);
  assert.equal(r.body.totalCents, 450);
  assert.ok(!Number.isNaN(Date.parse(r.body.createdAt)));
  assert.equal((await call('GET', `/products/${p.id}`)).body.stock, 7);
  assert.equal((await call('GET', `/buyers/${b.id}`)).body.balanceCents, 550);
  assert.equal((await call('GET', `/purchases/${r.body.id}`)).status, 200);
  assert.equal((await call('GET', '/purchases')).body.length, 1);
  assert.equal((await call('GET', `/buyers/${b.id}/purchases`)).body.length, 1);
});

test('insufficient stock and balance change nothing', async () => {
  const s = await mkStore();
  const p = await mkProduct(s.id, { stock: 2 });
  const b = await mkBuyer({ balanceCents: 200 });
  let r = await call('POST', '/purchases', { buyerId: b.id, productId: p.id, quantity: 3 });
  assert.equal(r.status, 409);
  r = await call('POST', '/purchases', { buyerId: b.id, productId: p.id, quantity: 2 });
  assert.equal(r.status, 409); // total 300 > balance 200
  assert.equal((await call('GET', `/products/${p.id}`)).body.stock, 2);
  assert.equal((await call('GET', `/buyers/${b.id}`)).body.balanceCents, 200);
  assert.equal((await call('GET', '/purchases')).body.length, 0);
});

test('purchase validation: 400 for bad input, 404 for unknown references', async () => {
  const s = await mkStore();
  const p = await mkProduct(s.id);
  const b = await mkBuyer();
  const good = { buyerId: b.id, productId: p.id, quantity: 1 };
  for (const bad of [
    { ...good, quantity: 0 },
    { ...good, quantity: 1.5 },
    { ...good, quantity: '1' },
    { ...good, buyerId: undefined },
    { ...good, productId: 'x' },
  ]) {
    assert.equal((await call('POST', '/purchases', bad)).status, 400, JSON.stringify(bad));
  }
  assert.equal((await call('POST', '/purchases', { ...good, buyerId: 999 })).status, 404);
  assert.equal((await call('POST', '/purchases', { ...good, productId: 999 })).status, 404);
});

test('deletes blocked when purchases exist', async () => {
  const s = await mkStore();
  const p = await mkProduct(s.id);
  const b = await mkBuyer();
  await call('POST', '/purchases', { buyerId: b.id, productId: p.id, quantity: 1 });
  assert.equal((await call('DELETE', `/products/${p.id}`)).status, 409);
  assert.equal((await call('DELETE', `/buyers/${b.id}`)).status, 409);
  assert.equal((await call('DELETE', `/stores/${s.id}`)).status, 409);
});

test('invalid input on stores and buyers returns 400 with error body', async () => {
  let r = await call('POST', '/stores', { name: '  ', location: 'x' });
  assert.equal(r.status, 400);
  assert.equal(typeof r.body.error, 'string');
  assert.equal((await call('POST', '/buyers', { name: 'A', email: 'a@x.com', balanceCents: -5 })).status, 400);
  assert.equal((await call('POST', '/buyers', { name: 'A', email: 5 })).status, 400);
  assert.equal((await call('POST', '/buyers', { name: 'A', email: 'a@x.com', balanceCents: null })).status, 400);
});

test('malformed, missing and non-object bodies give 400', async () => {
  let r = await call('POST', '/stores', undefined, '{bad');
  assert.equal(r.status, 400);
  assert.equal(typeof r.body.error, 'string');
  assert.equal((await call('POST', '/stores')).status, 400); // no body
  assert.equal((await call('POST', '/stores', undefined, '[1]')).status, 400);
  assert.equal((await call('POST', '/stores', undefined, '"str"')).status, 400);
  assert.equal((await call('POST', '/buyers', undefined, 'null')).status, 400);
  assert.equal((await call('POST', '/purchases')).status, 400);
  assert.equal((await call('PUT', '/stores/1')).status, 404); // unknown id wins/no crash
});

test('404 for unknown ids, non-integer ids and unknown routes', async () => {
  for (const path of ['/stores/99', '/stores/abc', '/stores/1.5', '/products/99', '/buyers/-1', '/purchases/99', '/nope']) {
    const r = await call('GET', path);
    assert.equal(r.status, 404, path);
    assert.equal(typeof r.body.error, 'string');
  }
  assert.equal((await call('DELETE', '/stores/abc')).status, 404);
});

test('PUT /buyers requires balanceCents and leaves the buyer unchanged otherwise', async () => {
  const b = await mkBuyer({ balanceCents: 500 });
  const r = await call('PUT', `/buyers/${b.id}`, { name: 'New', email: 'new@x.com' });
  assert.equal(r.status, 400);
  assert.deepEqual((await call('GET', `/buyers/${b.id}`)).body, b);
});
