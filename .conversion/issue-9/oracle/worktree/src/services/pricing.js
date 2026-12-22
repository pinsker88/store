import { conflict } from '../errors.js';

// floor(a * b / c) without losing precision.
export const mulDiv = (a, b, c) => (c === 0 ? 0 : Number((BigInt(a) * BigInt(b)) / BigInt(c)));

function promotionDiscount(promotion, line) {
  if (promotion.categoryId !== null && promotion.categoryId !== line.categoryId) return 0;
  if (promotion.type === 'PERCENT') {
    return Math.floor((line.priceCents * line.quantity * promotion.percent) / 100);
  }
  const group = promotion.buyQuantity + promotion.getQuantity;
  return Math.floor(line.quantity / group) * promotion.getQuantity * line.priceCents;
}

// Discounts apply in this order, each on what is left after the one before:
// the best promotion per line, coupon, loyalty tier, points (1 point = 1 cent, up to half).
export function priceOrder({ lines, promotions, coupon, tier, points }) {
  const items = lines.map((line) => ({
    productId: line.id,
    quantity: line.quantity,
    unitPriceCents: line.priceCents,
    discountCents: Math.max(0, ...promotions.map((p) => promotionDiscount(p, line))),
  }));
  const net = (i) => i.unitPriceCents * i.quantity - i.discountCents;
  const subtotalCents = items.reduce((sum, i) => sum + i.unitPriceCents * i.quantity, 0);
  const afterPromotions = items.reduce((sum, i) => sum + net(i), 0);

  if (coupon && afterPromotions < coupon.minSpendCents) {
    throw conflict(`Coupon requires a spend of at least ${coupon.minSpendCents} cents`);
  }
  const couponDiscountCents = coupon ? Math.min(coupon.amountCents, afterPromotions) : 0;
  const afterCoupon = afterPromotions - couponDiscountCents;
  const tierDiscountCents = Math.floor((afterCoupon * tier.discountPercent) / 100);
  const afterTier = afterCoupon - tierDiscountCents;
  const pointsRedeemed = Math.min(points, Math.floor(afterTier / 2));
  const totalCents = afterTier - pointsRedeemed;

  // Split the total over the lines so that the shares add up to it exactly.
  let seen = 0;
  for (const item of items) {
    const before = mulDiv(totalCents, seen, afterPromotions);
    seen += net(item);
    item.paidCents = mulDiv(totalCents, seen, afterPromotions) - before;
  }
  return {
    items,
    totals: {
      subtotalCents,
      promotionDiscountCents: subtotalCents - afterPromotions,
      couponDiscountCents,
      tierDiscountCents,
      pointsRedeemed,
      totalCents,
    },
  };
}
