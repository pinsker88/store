using Store.Api.Services;
using static Store.Api.Http;
using static Store.Api.Validation;

namespace Store.Api.Endpoints;

// A purchase is a single product paid on the spot at full price. See orders for the rest.
public static class PurchasesEndpoints
{
    public static void MapPurchases(this IEndpointRouteBuilder app)
    {
        var r = app.MapGroup("/purchases");

        r.MapGet("/", async (Db db) => Ok(await db.Many<Purchase>("select * from purchases order by id")));

        r.MapPost("/", async (HttpContext ctx, Db db) =>
        {
            var body = RequireBody(ctx.Body());
            var buyerId = RequireId(body, "buyerId");
            var productId = RequireId(body, "productId");
            var quantity = RequireInt(body, "quantity", 1);

            var purchase = await db.Tx(async tx =>
            {
                var buyer = await Records.Lookup<Buyer>(tx, "buyers", buyerId, "Buyer", true);
                var product = await Records.Lookup<Product>(tx, "products", productId, "Product", true);
                if (product.Stock < quantity) throw Errors.Conflict("Insufficient stock");
                var totalCents = product.PriceCents * quantity;
                if (buyer.BalanceCents < totalCents) throw Errors.Conflict("Insufficient balance");

                await Inventory.ChangeStock(tx, productId, -quantity, "PURCHASE");
                await Loyalty.Charge(tx, buyer, totalCents);
                return await tx.Insert<Purchase>("purchases", new Dictionary<string, object?>
                {
                    ["buyerId"] = buyerId,
                    ["productId"] = productId,
                    ["storeId"] = product.StoreId,
                    ["quantity"] = quantity,
                    ["unitPriceCents"] = product.PriceCents,
                    ["totalCents"] = totalCents,
                });
            });
            return Created(purchase);
        });

        r.MapGet("/{id}", async (string id, Db db) => Ok(await Records.FindById<Purchase>(db, "purchases", id)));
    }
}
