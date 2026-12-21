namespace Store.Api.Services;

public record Tier(string Name, long MinSpendCents, long DiscountPercent, long PointsPerDollar);

public static class Loyalty
{
    public static readonly Tier[] Tiers =
    [
        new("GOLD", 200_000, 5, 3),
        new("SILVER", 50_000, 2, 2),
        new("BRONZE", 0, 0, 1),
    ];

    public static Tier TierOf(Buyer buyer) => Tiers.First(t => buyer.LifetimeSpendCents >= t.MinSpendCents);

    // Takes payment from a locked buyer and returns the points earned, at the tier held before it.
    public static async Task<long> Charge(ISql tx, Buyer buyer, long cents)
    {
        var points = cents / 100 * TierOf(buyer).PointsPerDollar;
        await tx.Exec(
            """
            update buyers set balance_cents = balance_cents - @cents, lifetime_spend_cents = lifetime_spend_cents + @cents,
              points = points + @points where id = @id
            """,
            new { id = buyer.Id, cents, points });
        return points;
    }

    // Gives money back and takes earned points away; points already spent are forgiven.
    public static Task Refund(ISql tx, long buyerId, long cents, long points) => tx.Exec(
        """
        update buyers set balance_cents = balance_cents + @cents, lifetime_spend_cents = lifetime_spend_cents - @cents,
          points = greatest(points - @points, 0) where id = @id
        """,
        new { id = buyerId, cents, points });

    private class Stats
    {
        public DateTime? LastSaleAt { get; set; }
        public bool? Inactive { get; set; }
        public long OrderCount { get; set; }
        public long OpenTickets { get; set; }
    }

    // segment: NEW (never bought), AT_RISK (nothing for 90 days), VIP (gold) or ACTIVE.
    public static async Task<Profile> GetProfile(ISql db, Buyer buyer)
    {
        var stats = (await db.One<Stats>(
            """
            select (select max(sold_at) from sales where buyer_id = @id) as last_sale_at,
              (select max(sold_at) < now() - interval '90 days' from sales where buyer_id = @id) as inactive,
              (select count(*) from orders where buyer_id = @id) as order_count,
              (select count(*) from tickets where buyer_id = @id and status in ('OPEN', 'IN_PROGRESS')) as open_tickets
            """,
            new { id = buyer.Id }))!;
        var tier = TierOf(buyer).Name;
        var segment = "ACTIVE";
        if (stats.LastSaleAt == null) segment = "NEW";
        else if (stats.Inactive == true) segment = "AT_RISK";
        else if (tier == "GOLD") segment = "VIP";
        return new Profile
        {
            BuyerId = buyer.Id,
            Tier = tier,
            Segment = segment,
            Points = buyer.Points,
            LifetimeSpendCents = buyer.LifetimeSpendCents,
            LastSaleAt = stats.LastSaleAt,
            OrderCount = stats.OrderCount,
            OpenTickets = stats.OpenTickets,
        };
    }
}
