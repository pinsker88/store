import { test } from 'node:test';
import assert from 'node:assert/strict';
import { expireOrders } from '../src/services/orders.js';
import { call, db, mkBuyer, mkProduct, mkStore } from './helpers.js';

const get = async (path) => (await call('GET', path)).body;
const order = (over = {}) =>
  call('POST', '/orders', { buyerId: 1, storeId: 1, items: [{ productId: 1, quantity: 3 }], ...over });

// Store 1, product 1 ($10, stock 10) and buyer 1 ($1000).
async function seed() {
  await mkStore();
  await mkProduct(1, { priceCents: 1000, sku: 'PEN' });
  await mkBuyer({ balanceCents: 100_000 });
}
async function completedOrder(over) {
  const { id } = (await order(over)).body;
  for (const step of ['pay', 'ready', 'complete']) {
    assert.equal((await call('POST', `/orders/${id}/${step}`)).status, 200, step);
  }
  return id;
}
async function assertStockMatchesMovements() {
  const wrong = await db.many(
    `select p.id from products p left join stock_movements m on m.product_id = p.id
     group by p.id having p.stock <> coalesce(sum(m.change), 0)`,
  );
  assert.deepEqual(wrong, []);
}

test('order reserves stock, then charges and earns points when paid', async () => {
  await seed();
  const r = await order();
  assert.equal(r.status, 201);
  assert.equal(r.body.status, 'PENDING');
  assert.equal(r.body.totalCents, 3000);
  assert.equal((await get('/products/1')).stock, 7);
  assert.equal((await get('/buyers/1')).balanceCents, 100_000);

  const paid = await call('POST', '/orders/1/pay');
  assert.equal(paid.body.status, 'PAID');
  assert.equal(paid.body.pointsEarned, 30);
  assert.equal((await get('/buyers/1')).balanceCents, 97_000);
  assert.equal((await call('POST', '/orders/1/pay')).status, 409);
  assert.equal((await call('POST', '/orders/1/complete')).status, 409, 'must be READY first');
  await assertStockMatchesMovements();
});

test('cancelling a paid order gives everything back', async () => {
  await seed();
  await db.many('update buyers set points = 500');
  await call('POST', '/coupons', { code: 'five', amountCents: 500, usageLimit: 1 });
  const r = await order({ couponCode: 'FIVE', redeemPoints: 200 });
  assert.equal(r.body.totalCents, 2300);
  assert.equal((await order({ couponCode: 'five' })).status, 409, 'usage limit');
  await call('POST', '/orders/1/pay');
  assert.equal((await get('/buyers/1/profile')).points, 323);

  const cancelled = await call('POST', '/orders/1/cancel');
  assert.equal(cancelled.body.status, 'CANCELLED');
  assert.equal(cancelled.body.refundedCents, 2300);
  const profile = await get('/buyers/1/profile');
  assert.equal(profile.points, 500);
  assert.equal(profile.lifetimeSpendCents, 0);
  assert.equal((await get('/buyers/1')).balanceCents, 100_000);
  assert.equal((await get('/products/1')).stock, 10);
  assert.equal((await get('/coupons'))[0].timesUsed, 0);
  assert.equal((await call('POST', '/orders/1/cancel')).status, 409);
  await assertStockMatchesMovements();
});

test('unpaid orders expire', async () => {
  await seed();
  await order();
  await order();
  await db.many("update orders set expires_at = now() - interval '1 minute' where id = 1");
  assert.equal((await call('POST', '/orders/1/pay')).status, 409);
  await expireOrders(db);
  assert.equal((await get('/orders/1')).status, 'EXPIRED');
  assert.equal((await get('/orders/2')).status, 'PENDING');
  assert.equal((await get('/products/1')).stock, 7);
});

test('partial returns refund exactly what was paid; damaged items are not restocked', async () => {
  await seed();
  await call('POST', '/coupons', { code: 'C', amountCents: 100, usageLimit: 9 });
  const id = await completedOrder({ couponCode: 'C' }); // 2900 for 3, so not divisible
  const giveBack = (quantity, reason) =>
    call('POST', `/orders/${id}/returns`, { items: [{ productId: 1, quantity }], reason });

  let r = await giveBack(1, 'DAMAGED');
  assert.equal(r.body.refundedCents, 966);
  assert.equal(r.body.status, 'COMPLETED');
  assert.equal((await get('/products/1')).stock, 7);
  assert.equal((await get('/reports/sales'))[0].units, 2);
  assert.equal((await giveBack(3, 'UNWANTED')).status, 409);
  r = await giveBack(2, 'UNWANTED');
  assert.equal(r.body.refundedCents, 2900);
  assert.equal(r.body.status, 'RETURNED');
  assert.equal((await get('/products/1')).stock, 9);
  assert.equal((await get('/buyers/1')).balanceCents, 100_000);
  assert.equal((await get('/buyers/1/profile')).points, 0);
  assert.equal((await get('/reports/sales'))[0].revenueCents, 0);
});

test('returns end after 30 days', async () => {
  await seed();
  const id = await completedOrder();
  await db.many("update orders set completed_at = now() - interval '31 days'");
  const r = await call('POST', `/orders/${id}/returns`, { items: [{ productId: 1, quantity: 1 }], reason: 'UNWANTED' });
  assert.equal(r.status, 409);
});

test('order validation', async () => {
  await seed();
  await call('POST', '/stores', { name: 'Other', location: 'X' });
  const item = { productId: 1, quantity: 1 };
  for (const bad of [{ items: [] }, { items: 'x' }, { items: [null] }, { items: [item, item] },
    { items: [{ ...item, quantity: 0 }] }, { redeemPoints: -1 }]) {
    assert.equal((await order(bad)).status, 400, JSON.stringify(bad));
  }
  for (const missing of [{ buyerId: 9 }, { storeId: 9 }, { storeId: 2 }, { couponCode: 'NO' },
    { items: [{ productId: 9, quantity: 1 }] }]) {
    assert.equal((await order(missing)).status, 404, JSON.stringify(missing));
  }
  assert.equal((await order({ items: [{ ...item, quantity: 11 }] })).status, 409);
  assert.equal((await order({ redeemPoints: 1 })).status, 409);
  assert.equal((await get('/products/1')).stock, 10);
  assert.equal((await call('GET', '/orders/9')).status, 404);
  assert.equal((await call('POST', '/orders/x/pay')).status, 404);
});

test('order listing filters and pages', async () => {
  await seed();
  for (let i = 0; i < 3; i++) await order({ items: [{ productId: 1, quantity: 1 }] });
  await call('POST', '/orders/2/pay');
  const r = await get('/orders?status=PENDING&buyerId=1&pageSize=1&page=2');
  assert.deepEqual(r.items.map((o) => o.id), [1]);
  assert.equal(r.total, 2);
  assert.equal((await call('GET', '/orders?status=NOPE')).status, 400);
  assert.equal((await call('GET', '/orders?page=0')).status, 400);
});

test('parallel orders, purchases and transfers never oversell or deadlock', async () => {
  await seed();
  await call('POST', '/stores', { name: 'Other', location: 'X' });
  await mkProduct(1, { name: 'Ink', priceCents: 100, stock: 10, sku: 'INK' });
  const both = [{ productId: 1, quantity: 1 }, { productId: 2, quantity: 1 }];
  const results = await Promise.all(Array.from({ length: 10 }, () => [
    order({ items: both }),
    order({ items: [...both].reverse() }),
    call('POST', '/purchases', { buyerId: 1, productId: 1, quantity: 1 }),
    call('POST', '/inventory/transfers', { productId: 2, toStoreId: 2, quantity: 1 }),
  ]).flat());
  assert.deepEqual([...new Set(results.map((r) => r.status))].sort(), [201, 409]);
  assert.equal((await get('/products/1')).stock, 0);
  await assertStockMatchesMovements();
});

test('transfer lists the product in the other store once', async () => {
  await seed();
  await call('POST', '/stores', { name: 'Other', location: 'X' });
  const move = (over) => call('POST', '/inventory/transfers', { productId: 1, toStoreId: 2, quantity: 4, ...over });
  let r = await move();
  assert.equal(r.status, 201);
  assert.equal(r.body.from.stock, 6);
  assert.equal(r.body.to.stock, 4);
  r = await move();
  assert.equal(r.body.to.stock, 8);
  assert.equal((await move()).status, 409, 'insufficient stock');
  assert.equal((await move({ toStoreId: 1 })).status, 409, 'same store');
  assert.equal((await get('/stores/2/products')).length, 1);
  assert.equal((await get('/products/1/movements')).length, 3);
  await mkProduct(1);
  assert.equal((await move({ productId: r.body.to.id + 1 })).status, 404);
});

test('low stock lists products at or below their reorder level', async () => {
  await seed();
  await mkProduct(1, { stock: 5, reorderLevel: 5 });
  assert.deepEqual((await get('/inventory/low-stock?storeId=1')).map((p) => p.id), [2]);
  assert.deepEqual(await get('/inventory/low-stock?storeId=2'), []);
});

test('tier follows spending and sets discount, segment and ticket priority', async () => {
  await seed();
  assert.equal((await get('/buyers/1/profile')).segment, 'NEW');
  await db.many('update buyers set lifetime_spend_cents = 200000');
  assert.equal((await order()).body.tierDiscountCents, 150);
  await call('POST', '/orders/1/pay');
  const t = await call('POST', '/tickets', { buyerId: 1, orderId: 1, subject: 'Late' });
  assert.equal(t.status, 201);
  assert.equal(t.body.priority, 'HIGH');
  const profile = await get('/buyers/1/profile');
  assert.equal(profile.segment, 'VIP');
  assert.equal(profile.points, 84); // 3 per dollar on $28.50
  assert.equal(profile.openTickets, 1);
  await db.many("update orders set paid_at = now() - interval '91 days'");
  assert.equal((await get('/buyers/1/profile')).segment, 'AT_RISK');
  assert.equal((await call('DELETE', '/buyers/1')).status, 409);
});

test('ticket workflow', async () => {
  await seed();
  await call('POST', '/tickets', { buyerId: 1, subject: 'Help' });
  const to = (status) => call('PUT', '/tickets/1/status', { status });
  const comment = (author) => call('POST', '/tickets/1/comments', { author, body: 'Hi' });
  assert.equal((await to('CLOSED')).status, 409);
  assert.equal((await to('RESOLVED')).status, 200);
  assert.equal((await comment('AGENT')).body.status, 'RESOLVED');
  assert.equal((await comment('BUYER')).body.status, 'OPEN');
  assert.deepEqual(await get('/tickets?overdue=true'), []);
  await db.many("update tickets set due_at = now() - interval '1 hour'");
  assert.equal((await get('/tickets?overdue=true')).length, 1);
  await to('RESOLVED');
  await to('CLOSED');
  assert.equal((await comment('BUYER')).status, 409);
  assert.equal((await get('/tickets/1')).comments.length, 2);
});

test('promotions apply to their category and period', async () => {
  await seed();
  await call('POST', '/categories', { name: 'Office' });
  assert.equal((await call('POST', '/categories', { name: 'Office' })).status, 409);
  await mkProduct(1, { priceCents: 1000, categoryId: 1 });
  const add = (over) => call('POST', '/promotions', { name: 'Sale', type: 'PERCENT', percent: 10, ...over });
  assert.equal((await add({ categoryId: 1 })).status, 201);
  assert.equal((await add({ percent: 50, startsAt: '2999-01-01' })).status, 201);
  assert.equal((await add({ percent: 50, startsAt: '2020-01-01', endsAt: '2020-02-01T00:00:00Z' })).status, 201);
  for (const bad of [{ percent: 101 }, { type: 'X' }, { endsAt: '2020-01-01' }, { startsAt: '2030-01-01T10:00' },
    { type: 'BUY_X_GET_Y', buyQuantity: 1 }]) {
    assert.equal((await add(bad)).status, 400, JSON.stringify(bad));
  }
  assert.equal((await add({ categoryId: 9 })).status, 404);
  const r = await order({ items: [{ productId: 1, quantity: 1 }, { productId: 2, quantity: 1 }] });
  assert.deepEqual(r.body.items.map((i) => i.discountCents), [0, 100]);
  assert.equal((await call('DELETE', '/categories/1')).status, 409);
  assert.equal((await call('DELETE', '/promotions/1')).status, 204);
});

test('reports cover purchases and paid orders within the period', async () => {
  await seed();
  await call('POST', '/stores', { name: 'Empty', location: 'X' });
  await call('POST', '/purchases', { buyerId: 1, productId: 1, quantity: 1 });
  await order();
  await order({ items: [{ productId: 1, quantity: 1 }] }); // not paid
  await call('POST', '/orders/1/pay');
  assert.deepEqual(await get('/reports/sales'), [
    { storeId: 1, name: 'Main', units: 4, revenueCents: 4000, buyers: 1 },
    { storeId: 2, name: 'Empty', units: 0, revenueCents: 0, buyers: 0 },
  ]);
  assert.deepEqual(await get('/reports/top-products?limit=1'), [
    { productId: 1, name: 'Pen', units: 4, revenueCents: 4000 },
  ]);
  assert.deepEqual(await get('/reports/top-products?to=2020-01-01'), []);
  assert.equal((await call('GET', '/reports/sales?from=yesterday')).status, 400);
});
