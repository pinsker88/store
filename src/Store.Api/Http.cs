using System.Text.Json;
using System.Text.Json.Nodes;
using Microsoft.AspNetCore.Http.Features;
using Npgsql;

namespace Store.Api;

public static class Http
{
    private const string BodyKey = "body";
    private const int BodyLimit = 100 * 1024;

    private static readonly Dictionary<string, string> UniqueMessages = new()
    {
        ["buyers_email_key"] = "Email already in use",
        ["categories_name_key"] = "Category already exists",
        ["products_store_sku_key"] = "SKU already exists in this store",
        ["coupons_pkey"] = "Coupon code already exists",
    };

    // The parsed JSON body; null when there is none.
    public static JsonNode? Body(this HttpContext ctx) => ctx.Items[BodyKey] as JsonNode;

    public static JsonObject Query(this HttpContext ctx) => Validation.Query(ctx.Request);

    // Turns every error into { "error": message }.
    public static async Task HandleErrors(HttpContext ctx, RequestDelegate next)
    {
        try
        {
            await next(ctx);
        }
        catch (Exception e)
        {
            if (ctx.Response.HasStarted) throw;
            var (status, message) = e switch
            {
                HttpError h => (h.Status, h.Message),
                BadHttpRequestException b => (b.StatusCode, "Invalid request"),
                PostgresException { SqlState: PostgresErrorCodes.UniqueViolation } p
                    when p.ConstraintName != null && UniqueMessages.TryGetValue(p.ConstraintName, out var m) => (409, m),
                _ => (500, "Internal server error"),
            };
            if (status == 500)
                ctx.RequestServices.GetRequiredService<ILogger<Program>>().LogError(e, "Request failed");
            ctx.Response.Clear();
            await Results.Json(new { error = message }, statusCode: status).ExecuteAsync(ctx);
        }
    }

    // Parses application/json bodies of up to 100 kB. Like JSON.parse with express.json's strict mode:
    // the body must be an object or an array, and anything else is malformed.
    public static async Task ParseJson(HttpContext ctx, RequestDelegate next)
    {
        var req = ctx.Request;
        var hasBody = req.ContentLength > 0 || req.Headers.TransferEncoding.Count > 0;
        if (hasBody && req.HasJsonContentType())
        {
            if (req.ContentLength > BodyLimit) throw new HttpError(413, "Invalid request");
            var sizeFeature = ctx.Features.Get<IHttpMaxRequestBodySizeFeature>();
            if (sizeFeature is { IsReadOnly: false }) sizeFeature.MaxRequestBodySize = BodyLimit;
            using var buffer = new MemoryStream();
            await req.Body.CopyToAsync(buffer);
            if (buffer.Length > BodyLimit) throw new HttpError(413, "Invalid request");
            if (buffer.Length == 0)
            {
                ctx.Items[BodyKey] = new JsonObject();
            }
            else
            {
                try
                {
                    using var doc = JsonDocument.Parse(buffer.ToArray());
                    if (doc.RootElement.ValueKind is not (JsonValueKind.Object or JsonValueKind.Array))
                        throw Errors.BadRequest("Malformed JSON");
                    ctx.Items[BodyKey] = Json.ToNode(doc.RootElement);
                }
                catch (JsonException)
                {
                    throw Errors.BadRequest("Malformed JSON");
                }
            }
        }
        await next(ctx);
    }

    public static IResult Ok(object value) => Results.Json(value);
    public static IResult Created(object value) => Results.Json(value, statusCode: 201);
}
