using System.Text.Json.Nodes;
using static Store.Api.Http;
using static Store.Api.Validation;

namespace Store.Api.Endpoints;

// Both reports take ?from= (inclusive) and ?to= (exclusive) and are net of returns.
public static class ReportsEndpoints
{
    private const string InPeriod =
        "(@from::timestamptz is null or sold_at >= @from) and (@to::timestamptz is null or sold_at < @to)";

    private static (DateTimeOffset? From, DateTimeOffset? To) Period(JsonObject query) => (
        Has(query, "from") ? RequireDate(query, "from") : null,
        Has(query, "to") ? RequireDate(query, "to") : null);

    public static void MapReports(this IEndpointRouteBuilder app)
    {
        var r = app.MapGroup("/reports");

        // Every store is listed, also without sales.
        r.MapGet("/sales", async (HttpContext ctx, Db db) =>
        {
            var (from, to) = Period(ctx.Query());
            return Ok(await db.Many<StoreSales>(
                $"""
                select s.id as store_id, s.name, coalesce(sum(v.quantity), 0)::bigint as units,
                  coalesce(sum(v.total_cents), 0)::bigint as revenue_cents, count(distinct v.buyer_id) as buyers
                from stores s left join sales v on v.store_id = s.id and {InPeriod}
                group by s.id order by revenue_cents desc, s.id
                """,
                new { from, to }));
        });

        r.MapGet("/top-products", async (HttpContext ctx, Db db) =>
        {
            var query = ctx.Query();
            var (from, to) = Period(query);
            var limit = QueryInt(query, "limit", 10, 1, 100);
            return Ok(await db.Many<ProductSales>(
                $"""
                select p.id as product_id, p.name, sum(v.quantity)::bigint as units,
                  sum(v.total_cents)::bigint as revenue_cents
                from sales v join products p on p.id = v.product_id
                where {InPeriod}
                group by p.id having sum(v.quantity) > 0 order by units desc, p.id limit @limit
                """,
                new { from, to, limit }));
        });
    }
}
