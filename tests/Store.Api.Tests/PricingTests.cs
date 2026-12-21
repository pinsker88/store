using Store.Api.Services;

namespace Store.Api.Tests;

public class PricingTests
{
    private static PriceLine Line(long id = 1, long? categoryId = null, long priceCents = 1000, long quantity = 1) =>
        new(id, categoryId, priceCents, quantity);

    private static PricedOrder Price(
        PriceLine[]? lines = null, Promotion[]? promotions = null, Coupon? coupon = null, long tierPercent = 0, long points = 0) =>
        Pricing.PriceOrder(lines ?? [Line()], promotions ?? [], coupon, tierPercent, points);

    private static Promotion Percent(long p, long? categoryId = null) =>
        new() { Type = "PERCENT", Percent = p, CategoryId = categoryId };

    private static Coupon Coupon(long amountCents, long minSpendCents) =>
        new() { AmountCents = amountCents, MinSpendCents = minSpendCents };

    [Fact]
    public void TheBestPromotionWinsAndPromotionsDoNotAddUp()
    {
        var buy2Get1 = new Promotion { Type = "BUY_X_GET_Y", BuyQuantity = 2, GetQuantity = 1 };
        Promotion[] promotions = [Percent(10), buy2Get1, Percent(90, 7)]; // the last one is for another category
        Assert.Equal(200, Price([Line(quantity: 2)], promotions).Totals.PromotionDiscountCents);
        Assert.Equal(2000, Price([Line(quantity: 7)], promotions).Totals.PromotionDiscountCents);
    }

    [Fact]
    public void DiscountsApplyInOrderEachOnTheRemainder()
    {
        var totals = Price([Line(priceCents: 10_000)], [Percent(10)], Coupon(1000, 9000), tierPercent: 5, points: 100_000).Totals;
        Assert.Equal(new OrderTotals(
            SubtotalCents: 10_000,
            PromotionDiscountCents: 1000,
            CouponDiscountCents: 1000,
            TierDiscountCents: 400,
            PointsRedeemed: 3800, // at most half of 7600
            TotalCents: 3800), totals);
    }

    [Fact]
    public void CouponMinimumSpendCountsAfterPromotionsAndItNeverExceedsThePrice()
    {
        var coupon = Coupon(5000, 1000);
        Assert.Equal(0, Price(coupon: coupon).Totals.TotalCents);
        var e = Assert.Throws<HttpError>(() => Price(coupon: coupon, promotions: [Percent(1)]));
        Assert.Equal(409, e.Status);
    }

    [Fact]
    public void LineSharesAddUpToTheTotal()
    {
        var lines = new long[] { 1, 2, 3 }.Select(id => Line(id, priceCents: 333)).ToArray();
        var priced = Price(lines, coupon: Coupon(100, 0));
        Assert.Equal(899, priced.Totals.TotalCents);
        Assert.Equal([299L, 300L, 300L], priced.Items.Select(i => i.PaidCents));
        Assert.Equal([0L], Price(promotions: [Percent(100)]).Items.Select(i => i.PaidCents));
    }
}
