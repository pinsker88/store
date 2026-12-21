namespace Store.Api.Services;

public static class Orders
{
    private static readonly TimeSpan PaymentTime = TimeSpan.FromMinutes(30);
    private static readonly TimeSpan ReturnPeriod = TimeSpan.FromDays(30);

    public static readonly string[] Statuses = ["PENDING", "PAID", "READY", "COMPLETED", "CANCELLED", "EXPIRED", "RETURNED"];

    private static readonly Dictionary<string, string[]> Next = new()
    {
        ["PENDING"] = ["PAID", "CANCELLED", "EXPIRED"],
        ["PAID"] = ["READY", "CANCELLED"],
        ["READY"] = ["COMPLETED", "CANCELLED"],
        ["COMPLETED"] = ["RETURNED"],
    };

    private static void CheckTransition(Order order, string status)
    {
        if (!Next.TryGetValue(order.Status, out var next) || !next.Contains(status))
            throw Errors.Conflict($"Order is {order.Status} and cannot become {status}");
    }

    private static Task<List<OrderItem>> Items(ISql db, long orderId) =>
        db.Many<OrderItem>("select * from order_items where order_id = @orderId order by product_id", new { orderId });

    public static async Task<OrderWithItems> GetOrder(ISql db, string rawId)
    {
        var order = await Records.FindById<OrderWithItems>(db, "orders", rawId);
        order.Items = await Items(db, order.Id);
        return order;
    }

    // Runs fn on a locked order and returns the updated order.
    private static Task<OrderWithItems> WithOrder(Db db, string rawId, Func<ISql, Order, Task> fn) => db.Tx(async tx =>
    {
        var order = await Records.Lookup<Order>(tx, "orders", Records.ParseId(rawId), "Order", true);
        await fn(tx, order);
        return await GetOrder(tx, order.Id.ToString());
    });

    private static async Task<Coupon> UseCoupon(ISql tx, string code)
    {
        var coupon = await tx.One<Coupon>("select * from coupons where code = @code for update", new { code })
                     ?? throw Errors.NotFound("Coupon not found");
        if (coupon.ExpiresAt != null && coupon.ExpiresAt <= DateTime.UtcNow) throw Errors.Conflict("Coupon has expired");
        if (coupon.TimesUsed >= coupon.UsageLimit) throw Errors.Conflict("Coupon usage limit reached");
        await tx.Exec("update coupons set times_used = times_used + 1 where code = @code", new { code });
        return coupon;
    }

    // Reserves stock, points and the coupon; the buyer pays later.
    public static Task<OrderWithItems> CreateOrder(
        Db db, long buyerId, long storeId, List<ItemRequest> items, string? couponCode, long redeemPoints) => db.Tx(async tx =>
    {
        var buyer = await Records.Lookup<Buyer>(tx, "buyers", buyerId, "Buyer", true);
        await Records.Lookup<StoreRow>(tx, "stores", storeId, "Store");
        var products = (await Inventory.LockProducts(tx, items.Select(i => i.ProductId))).ToDictionary(p => p.Id);
        var lines = items.Select(i =>
        {
            if (!products.TryGetValue(i.ProductId, out var product) || product.StoreId != storeId)
                throw Errors.NotFound($"Product {i.ProductId} not found in this store");
            if (product.Stock < i.Quantity) throw Errors.Conflict($"Insufficient stock for product {i.ProductId}");
            return new PriceLine(product.Id, product.CategoryId, product.PriceCents, i.Quantity);
        }).ToList();
        if (buyer.Points < redeemPoints) throw Errors.Conflict("Insufficient points");
        var coupon = couponCode != null ? await UseCoupon(tx, couponCode) : null;
        var promotions = await tx.Many<Promotion>(
            "select * from promotions where starts_at <= now() and (ends_at is null or ends_at > now())");

        var priced = Pricing.PriceOrder(lines, promotions, coupon, Loyalty.TierOf(buyer).DiscountPercent, redeemPoints);
        var t = priced.Totals;
        var order = await tx.Insert<Order>("orders", new Dictionary<string, object?>
        {
            ["buyerId"] = buyerId,
            ["storeId"] = storeId,
            ["couponCode"] = couponCode,
            ["subtotalCents"] = t.SubtotalCents,
            ["promotionDiscountCents"] = t.PromotionDiscountCents,
            ["couponDiscountCents"] = t.CouponDiscountCents,
            ["tierDiscountCents"] = t.TierDiscountCents,
            ["pointsRedeemed"] = t.PointsRedeemed,
            ["totalCents"] = t.TotalCents,
            ["expiresAt"] = DateTimeOffset.UtcNow + PaymentTime,
        });
        foreach (var item in priced.Items)
        {
            await tx.Exec(
                """
                insert into order_items (order_id, product_id, quantity, unit_price_cents, discount_cents, paid_cents)
                values (@orderId, @ProductId, @Quantity, @UnitPriceCents, @DiscountCents, @PaidCents)
                """,
                new { orderId = order.Id, item.ProductId, item.Quantity, item.UnitPriceCents, item.DiscountCents, item.PaidCents });
            await Inventory.ChangeStock(tx, item.ProductId, -item.Quantity, "ORDER");
        }
        await tx.Exec("update buyers set points = points - @points where id = @buyerId",
            new { buyerId, points = order.PointsRedeemed });
        return await GetOrder(tx, order.Id.ToString());
    });

    public static Task<OrderWithItems> PayOrder(Db db, string rawId) => WithOrder(db, rawId, async (tx, order) =>
    {
        CheckTransition(order, "PAID");
        if (order.ExpiresAt <= DateTime.UtcNow) throw Errors.Conflict("Order has expired");
        var buyer = await Records.Lookup<Buyer>(tx, "buyers", order.BuyerId, "Buyer", true);
        if (buyer.BalanceCents < order.TotalCents) throw Errors.Conflict("Insufficient balance");
        var pointsEarned = await Loyalty.Charge(tx, buyer, order.TotalCents);
        await tx.Update<Order>("orders", order.Id, new Dictionary<string, object?>
        {
            ["status"] = "PAID", ["pointsEarned"] = pointsEarned, ["paidAt"] = DateTimeOffset.UtcNow,
        });
    });

    public static Task<OrderWithItems> ReadyOrder(Db db, string rawId) => WithOrder(db, rawId, async (tx, order) =>
    {
        CheckTransition(order, "READY");
        await tx.Update<Order>("orders", order.Id, new Dictionary<string, object?> { ["status"] = "READY" });
    });

    public static Task<OrderWithItems> CompleteOrder(Db db, string rawId) => WithOrder(db, rawId, async (tx, order) =>
    {
        CheckTransition(order, "COMPLETED");
        await tx.Update<Order>("orders", order.Id, new Dictionary<string, object?>
        {
            ["status"] = "COMPLETED", ["completedAt"] = DateTimeOffset.UtcNow,
        });
    });

    // Undoes everything the order reserved or charged.
    private static async Task Release(ISql tx, Order order, string status)
    {
        CheckTransition(order, status);
        await Records.Lookup<Buyer>(tx, "buyers", order.BuyerId, "Buyer", true);
        var refundedCents = order.Status == "PENDING" ? 0 : order.TotalCents;
        await Loyalty.Refund(tx, order.BuyerId, refundedCents, order.PointsEarned);
        await tx.Exec("update buyers set points = points + @points where id = @buyerId",
            new { buyerId = order.BuyerId, points = order.PointsRedeemed });
        foreach (var item in await Items(tx, order.Id))
            await Inventory.ChangeStock(tx, item.ProductId, item.Quantity, status);
        await tx.Exec("update coupons set times_used = times_used - 1 where code = @code", new { code = order.CouponCode });
        await tx.Update<Order>("orders", order.Id, new Dictionary<string, object?>
        {
            ["status"] = status, ["refundedCents"] = refundedCents,
        });
    }

    public static Task<OrderWithItems> CancelOrder(Db db, string rawId) =>
        WithOrder(db, rawId, (tx, order) => Release(tx, order, "CANCELLED"));

    // Releases orders that were not paid in time. Runs every minute.
    public static async Task ExpireOrders(Db db)
    {
        var due = await db.Many<long>("select id from orders where status = 'PENDING' and expires_at <= now() order by id");
        foreach (var id in due)
        {
            await db.Tx(async tx =>
            {
                var order = await Records.Lookup<Order>(tx, "orders", id, "Order", true);
                if (order.Status == "PENDING") await Release(tx, order, "EXPIRED"); // may have been cancelled meanwhile
            });
        }
    }

    // Refunds each item's share of what was paid. Damaged items do not go back into stock,
    // and points that were redeemed on the order are not given back.
    public static Task<OrderWithItems> ReturnItems(Db db, string rawId, List<ItemRequest> items, string reason) =>
        WithOrder(db, rawId, async (tx, order) =>
        {
            if (order.Status != "COMPLETED") throw Errors.Conflict("Only completed orders can be returned");
            if (DateTime.UtcNow - order.CompletedAt > ReturnPeriod) throw Errors.Conflict("Return period has ended");
            await Records.Lookup<Buyer>(tx, "buyers", order.BuyerId, "Buyer", true);

            var ordered = await Items(tx, order.Id);
            long refundCents = 0;
            foreach (var (productId, quantity) in items.OrderBy(i => i.ProductId))
            {
                var item = ordered.Find(i => i.ProductId == productId)
                           ?? throw Errors.BadRequest($"Product {productId} is not in this order");
                var returned = item.ReturnedQuantity + quantity;
                if (returned > item.Quantity) throw Errors.Conflict($"Too many returned of product {productId}");
                refundCents += Pricing.MulDiv(item.PaidCents, returned, item.Quantity)
                               - Pricing.MulDiv(item.PaidCents, item.ReturnedQuantity, item.Quantity);
                item.ReturnedQuantity = returned;
                await tx.Exec(
                    "update order_items set returned_quantity = @returned where order_id = @orderId and product_id = @productId",
                    new { orderId = order.Id, productId, returned });
                if (reason != "DAMAGED") await Inventory.ChangeStock(tx, productId, quantity, "RETURN");
            }

            var refundedCents = order.RefundedCents + refundCents;
            var pointsLost = Pricing.MulDiv(order.PointsEarned, refundedCents, order.TotalCents)
                             - Pricing.MulDiv(order.PointsEarned, order.RefundedCents, order.TotalCents);
            await Loyalty.Refund(tx, order.BuyerId, refundCents, pointsLost);
            var allReturned = ordered.All(i => i.ReturnedQuantity == i.Quantity);
            await tx.Update<Order>("orders", order.Id, new Dictionary<string, object?>
            {
                ["refundedCents"] = refundedCents, ["status"] = allReturned ? "RETURNED" : "COMPLETED",
            });
        });
}
