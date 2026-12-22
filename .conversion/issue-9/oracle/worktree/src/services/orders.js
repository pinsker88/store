import { badRequest, conflict, notFound } from '../errors.js';
import { findById, lookup, parseId } from '../records.js';
import { changeStock, lockProducts } from './inventory.js';
import { charge, refund, tierOf } from './loyalty.js';
import { mulDiv, priceOrder } from './pricing.js';

const PAYMENT_MINUTES = 30;
const RETURN_DAYS = 30;

const NEXT = {
  PENDING: ['PAID', 'CANCELLED', 'EXPIRED'],
  PAID: ['READY', 'CANCELLED'],
  READY: ['COMPLETED', 'CANCELLED'],
  COMPLETED: ['RETURNED'],
};

function checkTransition(order, status) {
  if (!NEXT[order.status]?.includes(status)) {
    throw conflict(`Order is ${order.status} and cannot become ${status}`);
  }
}

export async function getOrder(db, rawId) {
  const order = await findById(db, 'orders', rawId);
  const items = await db.many('select * from order_items where order_id = $1 order by product_id', [order.id]);
  return { ...order, items: items.map(({ orderId, ...item }) => item) };
}

// Runs fn on a locked order and returns the updated order.
function withOrder(db, rawId, fn) {
  return db.tx(async (tx) => {
    const order = await lookup(tx, 'orders', parseId(rawId), 'Order', true);
    await fn(tx, order);
    return getOrder(tx, order.id);
  });
}

async function useCoupon(tx, code) {
  const coupon = await tx.one('select * from coupons where code = $1 for update', [code]);
  if (!coupon) throw notFound('Coupon not found');
  if (coupon.expiresAt && coupon.expiresAt <= new Date()) throw conflict('Coupon has expired');
  if (coupon.timesUsed >= coupon.usageLimit) throw conflict('Coupon usage limit reached');
  await tx.many('update coupons set times_used = times_used + 1 where code = $1', [code]);
  return coupon;
}

// Reserves stock, points and the coupon; the buyer pays later.
export function createOrder(db, { buyerId, storeId, items, couponCode, redeemPoints }) {
  return db.tx(async (tx) => {
    const buyer = await lookup(tx, 'buyers', buyerId, 'Buyer', true);
    await lookup(tx, 'stores', storeId, 'Store');
    const products = new Map((await lockProducts(tx, items.map((i) => i.productId))).map((p) => [p.id, p]));
    const lines = items.map(({ productId, quantity }) => {
      const product = products.get(productId);
      if (product?.storeId !== storeId) throw notFound(`Product ${productId} not found in this store`);
      if (product.stock < quantity) throw conflict(`Insufficient stock for product ${productId}`);
      return { ...product, quantity };
    });
    if (buyer.points < redeemPoints) throw conflict('Insufficient points');
    const coupon = couponCode && await useCoupon(tx, couponCode);
    const promotions = await tx.many(
      'select * from promotions where starts_at <= now() and (ends_at is null or ends_at > now())',
    );

    const priced = priceOrder({ lines, promotions, coupon, tier: tierOf(buyer), points: redeemPoints });
    const order = await tx.insert('orders', {
      buyerId,
      storeId,
      couponCode,
      ...priced.totals,
      expiresAt: new Date(Date.now() + PAYMENT_MINUTES * 60_000),
    });
    for (const item of priced.items) {
      await tx.insert('order_items', { orderId: order.id, ...item });
      await changeStock(tx, item.productId, -item.quantity, 'ORDER');
    }
    await tx.many('update buyers set points = points - $2 where id = $1', [buyerId, order.pointsRedeemed]);
    return getOrder(tx, order.id);
  });
}

export function payOrder(db, rawId) {
  return withOrder(db, rawId, async (tx, order) => {
    checkTransition(order, 'PAID');
    if (order.expiresAt <= new Date()) throw conflict('Order has expired');
    const buyer = await lookup(tx, 'buyers', order.buyerId, 'Buyer', true);
    if (buyer.balanceCents < order.totalCents) throw conflict('Insufficient balance');
    const pointsEarned = await charge(tx, buyer, order.totalCents);
    await tx.update('orders', order.id, { status: 'PAID', pointsEarned, paidAt: new Date() });
  });
}

export function readyOrder(db, rawId) {
  return withOrder(db, rawId, async (tx, order) => {
    checkTransition(order, 'READY');
    await tx.update('orders', order.id, { status: 'READY' });
  });
}

export function completeOrder(db, rawId) {
  return withOrder(db, rawId, async (tx, order) => {
    checkTransition(order, 'COMPLETED');
    await tx.update('orders', order.id, { status: 'COMPLETED', completedAt: new Date() });
  });
}

// Undoes everything the order reserved or charged.
async function release(tx, order, status) {
  checkTransition(order, status);
  await lookup(tx, 'buyers', order.buyerId, 'Buyer', true);
  const refundedCents = order.status === 'PENDING' ? 0 : order.totalCents;
  await refund(tx, order.buyerId, refundedCents, order.pointsEarned);
  await tx.many('update buyers set points = points + $2 where id = $1', [order.buyerId, order.pointsRedeemed]);
  const items = await tx.many('select * from order_items where order_id = $1 order by product_id', [order.id]);
  for (const item of items) await changeStock(tx, item.productId, item.quantity, status);
  await tx.many('update coupons set times_used = times_used - 1 where code = $1', [order.couponCode]);
  await tx.update('orders', order.id, { status, refundedCents });
}

export const cancelOrder = (db, rawId) =>
  withOrder(db, rawId, (tx, order) => release(tx, order, 'CANCELLED'));

// Releases orders that were not paid in time. Runs every minute.
export async function expireOrders(db) {
  const due = await db.many("select id from orders where status = 'PENDING' and expires_at <= now() order by id");
  for (const { id } of due) {
    await db.tx(async (tx) => {
      const order = await lookup(tx, 'orders', id, 'Order', true);
      if (order.status === 'PENDING') await release(tx, order, 'EXPIRED'); // may have been cancelled meanwhile
    });
  }
}

// Refunds each item's share of what was paid. Damaged items do not go back into stock,
// and points that were redeemed on the order are not given back.
export function returnItems(db, rawId, { items, reason }) {
  return withOrder(db, rawId, async (tx, order) => {
    if (order.status !== 'COMPLETED') throw conflict('Only completed orders can be returned');
    if (Date.now() - order.completedAt > RETURN_DAYS * 24 * 3600_000) throw conflict('Return period has ended');
    await lookup(tx, 'buyers', order.buyerId, 'Buyer', true);

    const ordered = await tx.many('select * from order_items where order_id = $1', [order.id]);
    let refundCents = 0;
    for (const { productId, quantity } of [...items].sort((a, b) => a.productId - b.productId)) {
      const item = ordered.find((i) => i.productId === productId);
      if (!item) throw badRequest(`Product ${productId} is not in this order`);
      const returned = item.returnedQuantity + quantity;
      if (returned > item.quantity) throw conflict(`Too many returned of product ${productId}`);
      refundCents += mulDiv(item.paidCents, returned, item.quantity)
        - mulDiv(item.paidCents, item.returnedQuantity, item.quantity);
      item.returnedQuantity = returned;
      await tx.many(
        'update order_items set returned_quantity = $3 where order_id = $1 and product_id = $2',
        [order.id, productId, returned],
      );
      if (reason !== 'DAMAGED') await changeStock(tx, productId, quantity, 'RETURN');
    }

    const refundedCents = order.refundedCents + refundCents;
    const pointsLost = mulDiv(order.pointsEarned, refundedCents, order.totalCents)
      - mulDiv(order.pointsEarned, order.refundedCents, order.totalCents);
    await refund(tx, order.buyerId, refundCents, pointsLost);
    const allReturned = ordered.every((i) => i.returnedQuantity === i.quantity);
    await tx.update('orders', order.id, { refundedCents, status: allReturned ? 'RETURNED' : 'COMPLETED' });
  });
}
