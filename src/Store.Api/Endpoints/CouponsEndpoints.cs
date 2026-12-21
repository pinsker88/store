using static Store.Api.Http;
using static Store.Api.Validation;

namespace Store.Api.Endpoints;

public static class CouponsEndpoints
{
    public static void MapCoupons(this IEndpointRouteBuilder app)
    {
        var r = app.MapGroup("/coupons");

        r.MapGet("/", async (Db db) => Ok(await db.Many<Coupon>("select * from coupons order by code")));

        r.MapPost("/", async (HttpContext ctx, Db db) =>
        {
            var body = RequireBody(ctx.Body());
            var data = new Dictionary<string, object?>
            {
                ["code"] = RequireString(body, "code").ToUpperInvariant(),
                ["amountCents"] = RequireInt(body, "amountCents", 1),
                ["minSpendCents"] = Has(body, "minSpendCents") ? RequireInt(body, "minSpendCents", 0) : 0L,
                ["usageLimit"] = RequireInt(body, "usageLimit", 1),
                ["expiresAt"] = Has(body, "expiresAt") ? RequireDate(body, "expiresAt") : (DateTimeOffset?)null,
            };
            return Created(await db.Insert<Coupon>("coupons", data));
        });
    }
}
