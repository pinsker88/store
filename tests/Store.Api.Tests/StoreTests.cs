using System.Text.Json.Nodes;
using Store.Api.Services;

namespace Store.Api.Tests;

public class StoreTests(StoreFactory factory) : AppTest(factory)
{
    private Task<Response> Order(object? over = null) => Call("POST", "/orders", With(new()
    {
        ["buyerId"] = 1, ["storeId"] = 1, ["items"] = new[] { new { productId = 1, quantity = 3 } },
    }, over));

    private static object[] Items(params (long ProductId, long Quantity)[] items) =>
        items.Select(i => (object)new { productId = i.ProductId, quantity = i.Quantity }).ToArray();

    // Store 1, product 1 ($10, stock 10) and buyer 1 ($1000).
    private async Task Seed()
    {
        await MkStore();
        await MkProduct(1, new { priceCents = 1000, sku = "PEN" });
        await MkBuyer(new { balanceCents = 100_000 });
    }

    private async Task<long> CompletedOrder(object? over = null)
    {
        var id = N((await Order(over)).Body!["id"]);
        foreach (var step in new[] { "pay", "ready", "complete" })
            Assert.Equal(200, (await Call("POST", $"/orders/{id}/{step}")).Status);
        return id;
    }

    private async Task AssertStockMatchesMovements()
    {
        var wrong = await Db.Many<long>(
            """
            select p.id from products p left join stock_movements m on m.product_id = p.id
            group by p.id having p.stock <> coalesce(sum(m.change), 0)
            """);
        Assert.Empty(wrong);
    }

    [Fact]
    public async Task OrderReservesStockThenChargesAndEarnsPointsWhenPaid()
    {
        await Seed();
        var r = await Order();
        Assert.Equal(201, r.Status);
        Assert.Equal("PENDING", S(r.Body!["status"]));
        Assert.Equal(3000, N(r.Body!["totalCents"]));
        Assert.Equal(7, N((await Get("/products/1"))["stock"]));
        Assert.Equal(100_000, N((await Get("/buyers/1"))["balanceCents"]));

        var paid = await Call("POST", "/orders/1/pay");
        Assert.Equal("PAID", S(paid.Body!["status"]));
        Assert.Equal(30, N(paid.Body!["pointsEarned"]));
        Assert.Equal(97_000, N((await Get("/buyers/1"))["balanceCents"]));
        Assert.Equal(409, (await Call("POST", "/orders/1/pay")).Status);
        Assert.Equal(409, (await Call("POST", "/orders/1/complete")).Status); // must be READY first
        await AssertStockMatchesMovements();
    }

    [Fact]
    public async Task CancellingAPaidOrderGivesEverythingBack()
    {
        await Seed();
        await Db.Exec("update buyers set points = 500");
        await Call("POST", "/coupons", new { code = "five", amountCents = 500, usageLimit = 1 });
        var r = await Order(new { couponCode = "FIVE", redeemPoints = 200 });
        Assert.Equal(2300, N(r.Body!["totalCents"]));
        Assert.Equal(409, (await Order(new { couponCode = "five" })).Status); // usage limit
        await Call("POST", "/orders/1/pay");
        Assert.Equal(323, N((await Get("/buyers/1/profile"))["points"]));

        var cancelled = await Call("POST", "/orders/1/cancel");
        Assert.Equal("CANCELLED", S(cancelled.Body!["status"]));
        Assert.Equal(2300, N(cancelled.Body!["refundedCents"]));
        var profile = await Get("/buyers/1/profile");
        Assert.Equal(500, N(profile["points"]));
        Assert.Equal(0, N(profile["lifetimeSpendCents"]));
        Assert.Equal(100_000, N((await Get("/buyers/1"))["balanceCents"]));
        Assert.Equal(10, N((await Get("/products/1"))["stock"]));
        Assert.Equal(0, N((await Get("/coupons"))[0]!["timesUsed"]));
        Assert.Equal(409, (await Call("POST", "/orders/1/cancel")).Status);
        await AssertStockMatchesMovements();
    }

    [Fact]
    public async Task UnpaidOrdersExpire()
    {
        await Seed();
        await Order();
        await Order();
        await Db.Exec("update orders set expires_at = now() - interval '1 minute' where id = 1");
        Assert.Equal(409, (await Call("POST", "/orders/1/pay")).Status);
        await Orders.ExpireOrders(Db);
        Assert.Equal("EXPIRED", S((await Get("/orders/1"))["status"]));
        Assert.Equal("PENDING", S((await Get("/orders/2"))["status"]));
        Assert.Equal(7, N((await Get("/products/1"))["stock"]));
    }

    [Fact]
    public async Task PartialReturnsRefundExactlyWhatWasPaidDamagedItemsAreNotRestocked()
    {
        await Seed();
        await Call("POST", "/coupons", new { code = "C", amountCents = 100, usageLimit = 9 });
        var id = await CompletedOrder(new { couponCode = "C" }); // 2900 for 3, so not divisible
        Task<Response> GiveBack(long quantity, string reason) =>
            Call("POST", $"/orders/{id}/returns", new { items = Items((1, quantity)), reason });

        var r = await GiveBack(1, "DAMAGED");
        Assert.Equal(966, N(r.Body!["refundedCents"]));
        Assert.Equal("COMPLETED", S(r.Body!["status"]));
        Assert.Equal(7, N((await Get("/products/1"))["stock"]));
        Assert.Equal(2, N((await Get("/reports/sales"))[0]!["units"]));
        Assert.Equal(409, (await GiveBack(3, "UNWANTED")).Status);
        r = await GiveBack(2, "UNWANTED");
        Assert.Equal(2900, N(r.Body!["refundedCents"]));
        Assert.Equal("RETURNED", S(r.Body!["status"]));
        Assert.Equal(9, N((await Get("/products/1"))["stock"]));
        Assert.Equal(100_000, N((await Get("/buyers/1"))["balanceCents"]));
        Assert.Equal(0, N((await Get("/buyers/1/profile"))["points"]));
        Assert.Equal(0, N((await Get("/reports/sales"))[0]!["revenueCents"]));
    }

    [Fact]
    public async Task ReturnsEndAfter30Days()
    {
        await Seed();
        var id = await CompletedOrder();
        await Db.Exec("update orders set completed_at = now() - interval '31 days'");
        var r = await Call("POST", $"/orders/{id}/returns", new { items = Items((1, 1)), reason = "UNWANTED" });
        Assert.Equal(409, r.Status);
    }

    [Fact]
    public async Task OrderValidation()
    {
        await Seed();
        await Call("POST", "/stores", new { name = "Other", location = "X" });
        var item = new { productId = 1, quantity = 1 };
        object[] bad =
        [
            new { items = Array.Empty<object>() }, new { items = "x" }, new { items = new object?[] { null } },
            new { items = new[] { item, item } }, new { items = Items((1, 0)) }, new { redeemPoints = -1 },
        ];
        foreach (var b in bad) Assert.Equal(400, (await Order(b)).Status);
        object[] missing =
        [
            new { buyerId = 9 }, new { storeId = 9 }, new { storeId = 2 }, new { couponCode = "NO" },
            new { items = Items((9, 1)) },
        ];
        foreach (var m in missing) Assert.Equal(404, (await Order(m)).Status);
        Assert.Equal(409, (await Order(new { items = Items((1, 11)) })).Status);
        Assert.Equal(409, (await Order(new { redeemPoints = 1 })).Status);
        Assert.Equal(10, N((await Get("/products/1"))["stock"]));
        Assert.Equal(404, (await Call("GET", "/orders/9")).Status);
        Assert.Equal(404, (await Call("POST", "/orders/x/pay")).Status);
    }

    [Fact]
    public async Task OrderListingFiltersAndPages()
    {
        await Seed();
        for (var i = 0; i < 3; i++) await Order(new { items = Items((1, 1)) });
        await Call("POST", "/orders/2/pay");
        var r = await Get("/orders?status=PENDING&buyerId=1&pageSize=1&page=2");
        Assert.Equal([1L], r["items"]!.AsArray().Select(o => N(o!["id"])));
        Assert.Equal(2, N(r["total"]));
        Assert.Equal(400, (await Call("GET", "/orders?status=NOPE")).Status);
        Assert.Equal(400, (await Call("GET", "/orders?page=0")).Status);
    }

    [Fact]
    public async Task ParallelOrdersPurchasesAndTransfersNeverOversellOrDeadlock()
    {
        await Seed();
        await Call("POST", "/stores", new { name = "Other", location = "X" });
        await MkProduct(1, new { name = "Ink", priceCents = 100, stock = 10, sku = "INK" });
        var both = Items((1, 1), (2, 1));
        var results = await Task.WhenAll(Enumerable.Range(0, 10).SelectMany(_ => new[]
        {
            Order(new { items = both }),
            Order(new { items = Enumerable.Reverse(both).ToArray() }),
            Call("POST", "/purchases", new { buyerId = 1, productId = 1, quantity = 1 }),
            Call("POST", "/inventory/transfers", new { productId = 2, toStoreId = 2, quantity = 1 }),
        }));
        Assert.Equal([201, 409], results.Select(r => r.Status).Distinct().Order());
        Assert.Equal(0, N((await Get("/products/1"))["stock"]));
        await AssertStockMatchesMovements();
    }

    [Fact]
    public async Task TransferListsTheProductInTheOtherStoreOnce()
    {
        await Seed();
        await Call("POST", "/stores", new { name = "Other", location = "X" });
        Task<Response> Move(object? over = null) => Call("POST", "/inventory/transfers",
            With(new() { ["productId"] = 1, ["toStoreId"] = 2, ["quantity"] = 4 }, over));
        var r = await Move();
        Assert.Equal(201, r.Status);
        Assert.Equal(6, N(r.Body!["from"]!["stock"]));
        Assert.Equal(4, N(r.Body!["to"]!["stock"]));
        r = await Move();
        Assert.Equal(8, N(r.Body!["to"]!["stock"]));
        Assert.Equal(409, (await Move()).Status); // insufficient stock
        Assert.Equal(409, (await Move(new { toStoreId = 1 })).Status); // same store
        Assert.Single((await Get("/stores/2/products")).AsArray());
        Assert.Equal(3, (await Get("/products/1/movements")).AsArray().Count);
        await MkProduct(1);
        Assert.Equal(404, (await Move(new { productId = N(r.Body!["to"]!["id"]) + 1 })).Status);
    }

    [Fact]
    public async Task LowStockListsProductsAtOrBelowTheirReorderLevel()
    {
        await Seed();
        await MkProduct(1, new { stock = 5, reorderLevel = 5 });
        Assert.Equal([2L], (await Get("/inventory/low-stock?storeId=1")).AsArray().Select(p => N(p!["id"])));
        Assert.Empty((await Get("/inventory/low-stock?storeId=2")).AsArray());
    }

    [Fact]
    public async Task TierFollowsSpendingAndSetsDiscountSegmentAndTicketPriority()
    {
        await Seed();
        Assert.Equal("NEW", S((await Get("/buyers/1/profile"))["segment"]));
        await Db.Exec("update buyers set lifetime_spend_cents = 200000");
        Assert.Equal(150, N((await Order()).Body!["tierDiscountCents"]));
        await Call("POST", "/orders/1/pay");
        var t = await Call("POST", "/tickets", new { buyerId = 1, orderId = 1, subject = "Late" });
        Assert.Equal(201, t.Status);
        Assert.Equal("HIGH", S(t.Body!["priority"]));
        var profile = await Get("/buyers/1/profile");
        Assert.Equal("VIP", S(profile["segment"]));
        Assert.Equal(84, N(profile["points"])); // 3 per dollar on $28.50
        Assert.Equal(1, N(profile["openTickets"]));
        await Db.Exec("update orders set paid_at = now() - interval '91 days'");
        Assert.Equal("AT_RISK", S((await Get("/buyers/1/profile"))["segment"]));
        Assert.Equal(409, (await Call("DELETE", "/buyers/1")).Status);
    }

    [Fact]
    public async Task TicketWorkflow()
    {
        await Seed();
        await Call("POST", "/tickets", new { buyerId = 1, subject = "Help" });
        Task<Response> To(string status) => Call("PUT", "/tickets/1/status", new { status });
        Task<Response> Comment(string author) => Call("POST", "/tickets/1/comments", new { author, body = "Hi" });
        Assert.Equal(409, (await To("CLOSED")).Status);
        Assert.Equal(200, (await To("RESOLVED")).Status);
        Assert.Equal("RESOLVED", S((await Comment("AGENT")).Body!["status"]));
        Assert.Equal("OPEN", S((await Comment("BUYER")).Body!["status"]));
        Assert.Empty((await Get("/tickets?overdue=true")).AsArray());
        await Db.Exec("update tickets set due_at = now() - interval '1 hour'");
        Assert.Single((await Get("/tickets?overdue=true")).AsArray());
        await To("RESOLVED");
        await To("CLOSED");
        Assert.Equal(409, (await Comment("BUYER")).Status);
        Assert.Equal(2, (await Get("/tickets/1"))["comments"]!.AsArray().Count);
    }

    [Fact]
    public async Task PromotionsApplyToTheirCategoryAndPeriod()
    {
        await Seed();
        await Call("POST", "/categories", new { name = "Office" });
        Assert.Equal(409, (await Call("POST", "/categories", new { name = "Office" })).Status);
        await MkProduct(1, new { priceCents = 1000, categoryId = 1 });
        Task<Response> Add(object? over = null) => Call("POST", "/promotions",
            With(new() { ["name"] = "Sale", ["type"] = "PERCENT", ["percent"] = 10 }, over));
        Assert.Equal(201, (await Add(new { categoryId = 1 })).Status);
        Assert.Equal(201, (await Add(new { percent = 50, startsAt = "2999-01-01" })).Status);
        Assert.Equal(201, (await Add(new { percent = 50, startsAt = "2020-01-01", endsAt = "2020-02-01T00:00:00Z" })).Status);
        object[] bad =
        [
            new { percent = 101 }, new { type = "X" }, new { endsAt = "2020-01-01" }, new { startsAt = "2030-01-01T10:00" },
            new { type = "BUY_X_GET_Y", buyQuantity = 1 },
        ];
        foreach (var b in bad) Assert.Equal(400, (await Add(b)).Status);
        Assert.Equal(404, (await Add(new { categoryId = 9 })).Status);
        var r = await Order(new { items = Items((1, 1), (2, 1)) });
        Assert.Equal([0L, 100L], r.Body!["items"]!.AsArray().Select(i => N(i!["discountCents"])));
        Assert.Equal(409, (await Call("DELETE", "/categories/1")).Status);
        Assert.Equal(204, (await Call("DELETE", "/promotions/1")).Status);
    }

    [Fact]
    public async Task ReportsCoverPurchasesAndPaidOrdersWithinThePeriod()
    {
        await Seed();
        await Call("POST", "/stores", new { name = "Empty", location = "X" });
        await Call("POST", "/purchases", new { buyerId = 1, productId = 1, quantity = 1 });
        await Order();
        await Order(new { items = Items((1, 1)) }); // not paid
        await Call("POST", "/orders/1/pay");
        AssertJson(
            """
            [
              { "storeId": 1, "name": "Main", "units": 4, "revenueCents": 4000, "buyers": 1 },
              { "storeId": 2, "name": "Empty", "units": 0, "revenueCents": 0, "buyers": 0 }
            ]
            """,
            await Get("/reports/sales"));
        AssertJson("""[{ "productId": 1, "name": "Pen", "units": 4, "revenueCents": 4000 }]""",
            await Get("/reports/top-products?limit=1"));
        Assert.Empty((await Get("/reports/top-products?to=2020-01-01")).AsArray());
        Assert.Equal(400, (await Call("GET", "/reports/sales?from=yesterday")).Status);
    }
}
