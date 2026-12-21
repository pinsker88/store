using System.Text.Json.Nodes;
using static Store.Api.Http;
using static Store.Api.Validation;

namespace Store.Api.Endpoints;

public static class StoresEndpoints
{
    private static Dictionary<string, object?> Fields(JsonNode? raw)
    {
        var body = RequireBody(raw);
        return new() { ["name"] = RequireString(body, "name"), ["location"] = RequireString(body, "location") };
    }

    public static void MapStores(this IEndpointRouteBuilder app)
    {
        var r = app.MapGroup("/stores");

        r.MapGet("/", async (Db db) => Ok(await db.Many<StoreRow>("select * from stores order by id")));

        r.MapPost("/", async (HttpContext ctx, Db db) => Created(await db.Insert<StoreRow>("stores", Fields(ctx.Body()))));

        r.MapGet("/{id}", async (string id, Db db) => Ok(await Records.FindById<StoreRow>(db, "stores", id)));

        r.MapPut("/{id}", async (string id, HttpContext ctx, Db db) =>
        {
            var store = await Records.FindById<StoreRow>(db, "stores", id);
            return Ok(await db.Update<StoreRow>("stores", store.Id, Fields(ctx.Body())));
        });

        r.MapDelete("/{id}", async (string id, Db db) =>
        {
            await Records.Remove(db, "stores", id, "Store has products and cannot be deleted");
            return Results.NoContent();
        });

        r.MapGet("/{id}/products", async (string id, Db db) =>
        {
            var store = await Records.FindById<StoreRow>(db, "stores", id);
            return Ok(await db.Many<Product>("select * from products where store_id = @id order by id", new { id = store.Id }));
        });
    }
}
