namespace Store.Api.Services;

public record PriceLine(long Id, long? CategoryId, long PriceCents, long Quantity);

public record OrderTotals(
    long SubtotalCents,
    long PromotionDiscountCents,
    long CouponDiscountCents,
    long TierDiscountCents,
    long PointsRedeemed,
    long TotalCents);

public record PricedOrder(List<OrderItem> Items, OrderTotals Totals);

public static class Pricing
{
    // floor(a * b / c) for non-negative numbers, without overflow.
    public static long MulDiv(long a, long b, long c) => c == 0 ? 0 : (long)((Int128)a * b / c);

    private static long PromotionDiscount(Promotion promotion, PriceLine line)
    {
        if (promotion.CategoryId != null && promotion.CategoryId != line.CategoryId) return 0;
        if (promotion.Type == "PERCENT") return line.PriceCents * line.Quantity * promotion.Percent!.Value / 100;
        var group = promotion.BuyQuantity!.Value + promotion.GetQuantity!.Value;
        return line.Quantity / group * promotion.GetQuantity.Value * line.PriceCents;
    }

    // Discounts apply in this order, each on what is left after the one before:
    // the best promotion per line, coupon, loyalty tier, points (1 point = 1 cent, up to half).
    public static PricedOrder PriceOrder(
        IReadOnlyList<PriceLine> lines, IReadOnlyList<Promotion> promotions, Coupon? coupon, long tierDiscountPercent, long points)
    {
        var items = lines.Select(line => new OrderItem
        {
            ProductId = line.Id,
            Quantity = line.Quantity,
            UnitPriceCents = line.PriceCents,
            DiscountCents = promotions.Select(p => PromotionDiscount(p, line)).Append(0).Max(),
        }).ToList();
        static long Net(OrderItem i) => i.UnitPriceCents * i.Quantity - i.DiscountCents;
        var subtotalCents = items.Sum(i => i.UnitPriceCents * i.Quantity);
        var afterPromotions = items.Sum(Net);

        if (coupon != null && afterPromotions < coupon.MinSpendCents)
            throw Errors.Conflict($"Coupon requires a spend of at least {coupon.MinSpendCents} cents");
        var couponDiscountCents = coupon != null ? Math.Min(coupon.AmountCents, afterPromotions) : 0;
        var afterCoupon = afterPromotions - couponDiscountCents;
        var tierDiscountCents = afterCoupon * tierDiscountPercent / 100;
        var afterTier = afterCoupon - tierDiscountCents;
        var pointsRedeemed = Math.Min(points, afterTier / 2);
        var totalCents = afterTier - pointsRedeemed;

        // Split the total over the lines so that the shares add up to it exactly.
        long seen = 0;
        foreach (var item in items)
        {
            var before = MulDiv(totalCents, seen, afterPromotions);
            seen += Net(item);
            item.PaidCents = MulDiv(totalCents, seen, afterPromotions) - before;
        }
        return new PricedOrder(items, new OrderTotals(
            subtotalCents, subtotalCents - afterPromotions, couponDiscountCents, tierDiscountCents, pointsRedeemed, totalCents));
    }
}
