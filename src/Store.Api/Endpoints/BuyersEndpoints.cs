using System.Text.Json.Nodes;
using Store.Api.Services;
using static Store.Api.Http;
using static Store.Api.Validation;

namespace Store.Api.Endpoints;

public static class BuyersEndpoints
{
    private const string Columns = BuyerSummary.Columns; // the rest is in the profile

    private static Dictionary<string, object?> Fields(JsonObject body) =>
        new() { ["name"] = RequireString(body, "name"), ["email"] = RequireString(body, "email") };

    public static void MapBuyers(this IEndpointRouteBuilder app)
    {
        var r = app.MapGroup("/buyers");

        r.MapGet("/", async (Db db) => Ok(await db.Many<BuyerSummary>($"select {Columns} from buyers order by id")));

        r.MapPost("/", async (HttpContext ctx, Db db) =>
        {
            var body = RequireBody(ctx.Body());
            var data = Fields(body);
            // Absent means 0; an explicit null is invalid.
            data["balanceCents"] = body.ContainsKey("balanceCents") ? RequireInt(body, "balanceCents", 0) : 0L;
            return Created(await db.Insert<BuyerSummary>("buyers", data, Columns));
        });

        r.MapGet("/{id}", async (string id, Db db) => Ok(await Records.FindById<BuyerSummary>(db, "buyers", id, Columns)));

        r.MapPut("/{id}", async (string id, HttpContext ctx, Db db) =>
        {
            var buyer = await Records.FindById<BuyerSummary>(db, "buyers", id, Columns);
            var body = RequireBody(ctx.Body());
            var data = Fields(body);
            data["balanceCents"] = RequireInt(body, "balanceCents", 0);
            return Ok(await db.Update<BuyerSummary>("buyers", buyer.Id, data, Columns));
        });

        r.MapDelete("/{id}", async (string id, Db db) =>
        {
            await Records.Remove(db, "buyers", id, "Buyer has purchases, orders or tickets and cannot be deleted");
            return Results.NoContent();
        });

        r.MapGet("/{id}/purchases", async (string id, Db db) =>
        {
            var buyer = await Records.FindById<BuyerSummary>(db, "buyers", id, Columns);
            return Ok(await db.Many<Purchase>("select * from purchases where buyer_id = @id order by id", new { id = buyer.Id }));
        });

        r.MapGet("/{id}/profile", async (string id, Db db) =>
            Ok(await Loyalty.GetProfile(db, await Records.FindById<Buyer>(db, "buyers", id))));
    }
}
