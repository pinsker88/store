using System.Text.Json.Nodes;
using Store.Api.Services;
using static Store.Api.Http;
using static Store.Api.Validation;

namespace Store.Api.Endpoints;

public static class ProductsEndpoints
{
    // Editable fields, and the stock asked for, which goes through Inventory.ChangeStock.
    private static (Dictionary<string, object?> Data, long Stock) Fields(JsonNode? raw)
    {
        var body = RequireBody(raw);
        var data = new Dictionary<string, object?>
        {
            ["name"] = RequireString(body, "name"),
            ["priceCents"] = RequireInt(body, "priceCents", 0),
        };
        var stock = RequireInt(body, "stock", 0);
        data["sku"] = Has(body, "sku") ? RequireString(body, "sku") : null;
        data["categoryId"] = Has(body, "categoryId") ? RequireId(body, "categoryId") : (long?)null;
        data["reorderLevel"] = Has(body, "reorderLevel") ? RequireInt(body, "reorderLevel", 0) : 0L;
        return (data, stock);
    }

    private static async Task CheckCategory(ISql tx, Dictionary<string, object?> data)
    {
        if (data["categoryId"] is long categoryId) await Records.Lookup<Category>(tx, "categories", categoryId, "Category");
    }

    public static void MapProducts(this IEndpointRouteBuilder app)
    {
        var r = app.MapGroup("/products");

        r.MapGet("/", async (Db db) => Ok(await db.Many<Product>("select * from products order by id")));

        r.MapPost("/", async (HttpContext ctx, Db db) =>
        {
            var (data, stock) = Fields(ctx.Body());
            var storeId = RequireId(RequireBody(ctx.Body()), "storeId");
            var product = await db.Tx(async tx =>
            {
                await Records.Lookup<StoreRow>(tx, "stores", storeId, "Store");
                await CheckCategory(tx, data);
                var row = new Dictionary<string, object?> { ["storeId"] = storeId };
                foreach (var (k, v) in data) row[k] = v;
                row["stock"] = 0L;
                var created = await tx.Insert<Product>("products", row);
                await Inventory.ChangeStock(tx, created.Id, stock, "INITIAL");
                return await Records.Lookup<Product>(tx, "products", created.Id, "Product");
            });
            return Created(product);
        });

        r.MapGet("/{id}", async (string id, Db db) => Ok(await Records.FindById<Product>(db, "products", id)));

        r.MapPut("/{id}", async (string id, HttpContext ctx, Db db) =>
        {
            var productId = (await Records.FindById<Product>(db, "products", id)).Id;
            var product = await db.Tx(async tx =>
            {
                var old = await Records.Lookup<Product>(tx, "products", productId, "Product", true);
                var (data, stock) = Fields(ctx.Body()); // storeId is not editable
                await CheckCategory(tx, data);
                await tx.Update<Product>("products", productId, data);
                await Inventory.ChangeStock(tx, productId, stock - old.Stock, "ADJUSTMENT");
                return await Records.Lookup<Product>(tx, "products", productId, "Product");
            });
            return Ok(product);
        });

        r.MapDelete("/{id}", async (string id, Db db) =>
        {
            await Records.Remove(db, "products", id, "Product has purchases and cannot be deleted");
            return Results.NoContent();
        });

        r.MapGet("/{id}/movements", async (string id, Db db) =>
        {
            var product = await Records.FindById<Product>(db, "products", id);
            return Ok(await db.Many<StockMovement>(
                "select * from stock_movements where product_id = @id order by id", new { id = product.Id }));
        });
    }
}
