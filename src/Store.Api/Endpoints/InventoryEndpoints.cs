using static Store.Api.Http;
using static Store.Api.Validation;

namespace Store.Api.Endpoints;

public static class InventoryEndpoints
{
    public static void MapInventory(this IEndpointRouteBuilder app)
    {
        var r = app.MapGroup("/inventory");

        r.MapGet("/low-stock", async (HttpContext ctx, Db db) =>
        {
            var storeId = QueryInt(ctx.Query(), "storeId", null, 1);
            return Ok(await db.Many<Product>(
                """
                select * from products where stock <= reorder_level and (@storeId::bigint is null or store_id = @storeId)
                order by stock - reorder_level, id
                """,
                new { storeId }));
        });

        r.MapPost("/transfers", async (HttpContext ctx, Db db) =>
        {
            var body = RequireBody(ctx.Body());
            return Created(await Services.Inventory.Transfer(db,
                RequireId(body, "productId"),
                RequireId(body, "toStoreId"),
                RequireInt(body, "quantity", 1)));
        });
    }
}
