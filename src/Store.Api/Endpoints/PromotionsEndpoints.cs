using System.Text.Json.Nodes;
using static Store.Api.Http;
using static Store.Api.Validation;

namespace Store.Api.Endpoints;

public static class PromotionsEndpoints
{
    private static Dictionary<string, object?> Fields(JsonNode? raw)
    {
        var body = RequireBody(raw);
        var data = new Dictionary<string, object?>
        {
            ["name"] = RequireString(body, "name"),
            ["type"] = RequireOneOf(body, "type", "PERCENT", "BUY_X_GET_Y"),
            ["categoryId"] = Has(body, "categoryId") ? RequireId(body, "categoryId") : (long?)null,
        };
        var startsAt = Has(body, "startsAt") ? RequireDate(body, "startsAt") : DateTimeOffset.UtcNow;
        data["startsAt"] = startsAt;
        DateTimeOffset? endsAt = Has(body, "endsAt") ? RequireDate(body, "endsAt") : null;
        data["endsAt"] = endsAt;
        if (endsAt <= startsAt) throw Errors.BadRequest("endsAt must be after startsAt");
        if ((string)data["type"]! == "PERCENT")
        {
            data["percent"] = RequireInt(body, "percent", 1, 100);
        }
        else
        {
            data["buyQuantity"] = RequireInt(body, "buyQuantity", 1);
            data["getQuantity"] = RequireInt(body, "getQuantity", 1);
        }
        return data;
    }

    public static void MapPromotions(this IEndpointRouteBuilder app)
    {
        var r = app.MapGroup("/promotions");

        r.MapGet("/", async (Db db) => Ok(await db.Many<Promotion>("select * from promotions order by id")));

        r.MapPost("/", async (HttpContext ctx, Db db) =>
        {
            var data = Fields(ctx.Body());
            if (data["categoryId"] is long categoryId) await Records.Lookup<Category>(db, "categories", categoryId, "Category");
            return Created(await db.Insert<Promotion>("promotions", data));
        });

        r.MapDelete("/{id}", async (string id, Db db) =>
        {
            await Records.Remove(db, "promotions", id);
            return Results.NoContent();
        });
    }
}
