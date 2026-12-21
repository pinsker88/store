using System.Text.Json.Serialization;

namespace Store.Api;

// Rows as the API returns them. Properties follow the table's column order; money is in cents.

public class StoreRow
{
    public long Id { get; set; }
    public string Name { get; set; } = "";
    public string Location { get; set; } = "";
}

public class Category
{
    public long Id { get; set; }
    public string Name { get; set; } = "";
}

public class Product
{
    public long Id { get; set; }
    public long StoreId { get; set; }
    public string Name { get; set; } = "";
    public long PriceCents { get; set; }
    public long Stock { get; set; }
    public string? Sku { get; set; }
    public long? CategoryId { get; set; }
    public long ReorderLevel { get; set; }
}

public class StockMovement
{
    public long Id { get; set; }
    public long ProductId { get; set; }
    public long Change { get; set; }
    public string Reason { get; set; } = "";
    public DateTime CreatedAt { get; set; }
}

// What the buyers endpoints show; the rest is in the profile.
public class BuyerSummary
{
    public const string Columns = "id, name, email, balance_cents";
    public long Id { get; set; }
    public string Name { get; set; } = "";
    public string Email { get; set; } = "";
    public long BalanceCents { get; set; }
}

public class Buyer : BuyerSummary
{
    public long Points { get; set; }
    public long LifetimeSpendCents { get; set; }
}

public class Purchase
{
    public long Id { get; set; }
    public long BuyerId { get; set; }
    public long ProductId { get; set; }
    public long StoreId { get; set; }
    public long Quantity { get; set; }
    public long UnitPriceCents { get; set; }
    public long TotalCents { get; set; }
    public DateTime CreatedAt { get; set; }
}

public class Promotion
{
    public long Id { get; set; }
    public string Name { get; set; } = "";
    public string Type { get; set; } = "";
    public long? Percent { get; set; }
    public long? BuyQuantity { get; set; }
    public long? GetQuantity { get; set; }
    public long? CategoryId { get; set; }
    public DateTime StartsAt { get; set; }
    public DateTime? EndsAt { get; set; }
}

public class Coupon
{
    public string Code { get; set; } = "";
    public long AmountCents { get; set; }
    public long MinSpendCents { get; set; }
    public long UsageLimit { get; set; }
    public long TimesUsed { get; set; }
    public DateTime? ExpiresAt { get; set; }
}

public class Order
{
    public long Id { get; set; }
    public long BuyerId { get; set; }
    public long StoreId { get; set; }
    public string Status { get; set; } = "";
    public long SubtotalCents { get; set; }
    public long PromotionDiscountCents { get; set; }
    public string? CouponCode { get; set; }
    public long CouponDiscountCents { get; set; }
    public long TierDiscountCents { get; set; }
    public long PointsRedeemed { get; set; }
    public long TotalCents { get; set; }
    public long PointsEarned { get; set; }
    public long RefundedCents { get; set; }
    public DateTime CreatedAt { get; set; }
    public DateTime ExpiresAt { get; set; }
    public DateTime? PaidAt { get; set; }
    public DateTime? CompletedAt { get; set; }
}

public class OrderWithItems : Order
{
    [JsonPropertyOrder(1)] public List<OrderItem> Items { get; set; } = [];
}

public class OrderItem
{
    [JsonIgnore] public long OrderId { get; set; }
    public long ProductId { get; set; }
    public long Quantity { get; set; }
    public long UnitPriceCents { get; set; }
    public long DiscountCents { get; set; }
    public long PaidCents { get; set; } // this line's share of the order's totalCents
    public long ReturnedQuantity { get; set; }
}

public class Ticket
{
    public long Id { get; set; }
    public long BuyerId { get; set; }
    public long? OrderId { get; set; }
    public string Subject { get; set; } = "";
    public string Status { get; set; } = "";
    public string Priority { get; set; } = "";
    public DateTime CreatedAt { get; set; }
    public DateTime DueAt { get; set; }
}

public class TicketWithComments : Ticket
{
    [JsonPropertyOrder(1)] public List<TicketComment> Comments { get; set; } = [];
}

public class TicketComment
{
    public long Id { get; set; }
    public string Author { get; set; } = "";
    public string Body { get; set; } = "";
    public DateTime CreatedAt { get; set; }
}

public class Profile
{
    public long BuyerId { get; set; }
    public string Tier { get; set; } = "";
    public string Segment { get; set; } = "";
    public long Points { get; set; }
    public long LifetimeSpendCents { get; set; }
    public DateTime? LastSaleAt { get; set; }
    public long OrderCount { get; set; }
    public long OpenTickets { get; set; }
}

public class StoreSales
{
    public long StoreId { get; set; }
    public string Name { get; set; } = "";
    public long Units { get; set; }
    public long RevenueCents { get; set; }
    public long Buyers { get; set; }
}

public class ProductSales
{
    public long ProductId { get; set; }
    public string Name { get; set; } = "";
    public long Units { get; set; }
    public long RevenueCents { get; set; }
}

public record Transfer(Product From, Product To);

public record PagedList<T>(List<T> Items, long Page, long PageSize, long Total);

public record ItemRequest(long ProductId, long Quantity);
