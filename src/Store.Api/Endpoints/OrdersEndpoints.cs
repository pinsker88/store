using System.Text.Json.Nodes;
using Store.Api.Services;
using static Store.Api.Http;
using static Store.Api.Validation;

namespace Store.Api.Endpoints;

public static class OrdersEndpoints
{
    private static List<ItemRequest> RequireItems(JsonObject body)
    {
        if (body["items"] is not JsonArray array || array.Count < 1 || array.Count > 50)
            throw Errors.BadRequest("items must be an array of 1 to 50 items");
        var items = array.Select(node =>
        {
            var item = RequireBody(node);
            return new ItemRequest(RequireId(item, "productId"), RequireInt(item, "quantity", 1, 1000));
        }).ToList();
        if (items.Select(i => i.ProductId).Distinct().Count() < items.Count)
            throw Errors.BadRequest("items must not repeat a product");
        return items;
    }

    public static void MapOrders(this IEndpointRouteBuilder app)
    {
        var r = app.MapGroup("/orders");

        r.MapGet("/", async (HttpContext ctx, Db db) =>
        {
            var query = ctx.Query();
            var status = Has(query, "status") ? RequireOneOf(query, "status", Orders.Statuses) : null;
            var buyerId = QueryInt(query, "buyerId", null, 1);
            var page = QueryInt(query, "page", 1, 1)!.Value;
            var pageSize = QueryInt(query, "pageSize", 20, 1, 100)!.Value;
            const string where = "where (@status::text is null or status = @status) and (@buyerId::bigint is null or buyer_id = @buyerId)";
            var total = (await db.One<long?>($"select count(*) from orders {where}", new { status, buyerId }))!.Value;
            var items = await db.Many<Order>(
                $"select * from orders {where} order by id desc limit @pageSize offset @offset",
                new { status, buyerId, pageSize, offset = (page - 1) * pageSize });
            return Ok(new PagedList<Order>(items, page, pageSize, total));
        });

        r.MapPost("/", async (HttpContext ctx, Db db) =>
        {
            var body = RequireBody(ctx.Body());
            var buyerId = RequireId(body, "buyerId");
            var storeId = RequireId(body, "storeId");
            var items = RequireItems(body);
            var couponCode = Has(body, "couponCode") ? RequireString(body, "couponCode").ToUpperInvariant() : null;
            var redeemPoints = Has(body, "redeemPoints") ? RequireInt(body, "redeemPoints", 0) : 0;
            return Created(await Orders.CreateOrder(db, buyerId, storeId, items, couponCode, redeemPoints));
        });

        r.MapGet("/{id}", async (string id, Db db) => Ok(await Orders.GetOrder(db, id)));
        r.MapPost("/{id}/pay", async (string id, Db db) => Ok(await Orders.PayOrder(db, id)));
        r.MapPost("/{id}/ready", async (string id, Db db) => Ok(await Orders.ReadyOrder(db, id)));
        r.MapPost("/{id}/complete", async (string id, Db db) => Ok(await Orders.CompleteOrder(db, id)));
        r.MapPost("/{id}/cancel", async (string id, Db db) => Ok(await Orders.CancelOrder(db, id)));

        r.MapPost("/{id}/returns", async (string id, HttpContext ctx, Db db) =>
        {
            var body = RequireBody(ctx.Body());
            var items = RequireItems(body);
            var reason = RequireOneOf(body, "reason", "UNWANTED", "DAMAGED");
            return Ok(await Orders.ReturnItems(db, id, items, reason));
        });
    }
}
