import { test } from 'node:test';
import assert from 'node:assert/strict';
import { priceOrder } from '../src/services/pricing.js';

const bronze = { discountPercent: 0 };
const line = (over = {}) => ({ id: 1, categoryId: null, priceCents: 1000, quantity: 1, ...over });
const price = (over) => priceOrder({ lines: [line()], promotions: [], coupon: null, tier: bronze, points: 0, ...over });
const percent = (p, categoryId = null) => ({ type: 'PERCENT', percent: p, categoryId });

test('the best promotion wins and promotions do not add up', () => {
  const buy2get1 = { type: 'BUY_X_GET_Y', buyQuantity: 2, getQuantity: 1, categoryId: null };
  const promotions = [percent(10), buy2get1, percent(90, 7)]; // the last one is for another category
  assert.equal(price({ promotions, lines: [line({ quantity: 2 })] }).totals.promotionDiscountCents, 200);
  assert.equal(price({ promotions, lines: [line({ quantity: 7 })] }).totals.promotionDiscountCents, 2000);
});

test('discounts apply in order, each on the remainder', () => {
  const { totals } = price({
    lines: [line({ priceCents: 10_000 })],
    promotions: [percent(10)],
    coupon: { amountCents: 1000, minSpendCents: 9000 },
    tier: { discountPercent: 5 },
    points: 100_000,
  });
  assert.deepEqual(totals, {
    subtotalCents: 10_000,
    promotionDiscountCents: 1000,
    couponDiscountCents: 1000,
    tierDiscountCents: 400,
    pointsRedeemed: 3800, // at most half of 7600
    totalCents: 3800,
  });
});

test('coupon: minimum spend counts after promotions, and it never exceeds the price', () => {
  const coupon = { amountCents: 5000, minSpendCents: 1000 };
  assert.equal(price({ coupon }).totals.totalCents, 0);
  assert.throws(() => price({ coupon, promotions: [percent(1)] }), { status: 409 });
});

test('line shares add up to the total', () => {
  const lines = [1, 2, 3].map((id) => line({ id, priceCents: 333 }));
  const { items, totals } = price({ lines, coupon: { amountCents: 100, minSpendCents: 0 } });
  assert.equal(totals.totalCents, 899);
  assert.deepEqual(items.map((i) => i.paidCents), [299, 300, 300]);
  assert.deepEqual(price({ promotions: [percent(100)] }).items.map((i) => i.paidCents), [0]);
});
