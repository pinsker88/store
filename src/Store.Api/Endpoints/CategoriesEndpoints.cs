using static Store.Api.Http;
using static Store.Api.Validation;

namespace Store.Api.Endpoints;

public static class CategoriesEndpoints
{
    public static void MapCategories(this IEndpointRouteBuilder app)
    {
        var r = app.MapGroup("/categories");

        r.MapGet("/", async (Db db) => Ok(await db.Many<Category>("select * from categories order by id")));

        r.MapPost("/", async (HttpContext ctx, Db db) =>
        {
            var name = RequireString(RequireBody(ctx.Body()), "name");
            return Created(await db.Insert<Category>("categories", new Dictionary<string, object?> { ["name"] = name }));
        });

        r.MapDelete("/{id}", async (string id, Db db) =>
        {
            await Records.Remove(db, "categories", id, "Category is in use and cannot be deleted");
            return Results.NoContent();
        });
    }
}
