using System.Globalization;
using System.Text.Json;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;

namespace Store.Api;

// Checks on a parsed JSON body (or a query string turned into a JsonObject).
// Each Require* returns the value or throws a 400.
public static partial class Validation
{
    // Keeps every total far below 2^53, as the JavaScript version did.
    public const long MaxInt = 1_000_000_000;
    private const long MaxSafeInteger = 9_007_199_254_740_991;

    public static JsonObject RequireBody(JsonNode? body) =>
        body as JsonObject ?? throw Errors.BadRequest("Request body must be a JSON object");

    public static string RequireString(JsonObject body, string field)
    {
        // PostgreSQL text cannot hold NUL.
        if (AsString(body[field]) is not { } v || v.Trim().Length == 0 || v.Contains('\0'))
            throw Errors.BadRequest($"{field} must be a non-empty string");
        return v;
    }

    public static long RequireInt(JsonObject body, string field, long min, long max = MaxInt)
    {
        var d = AsNumber(body[field]);
        if (d is null || !double.IsFinite(d.Value) || Math.Floor(d.Value) != d.Value || d < min)
            throw Errors.BadRequest($"{field} must be an integer >= {min}");
        if (d > max) throw Errors.BadRequest($"{field} must be an integer <= {max}");
        return (long)d.Value;
    }

    // Any integer is accepted: an id that does not exist is a 404, not a 400.
    public static long RequireId(JsonObject body, string field) =>
        RequireInt(body, field, -MaxSafeInteger, MaxSafeInteger);

    public static string RequireOneOf(JsonObject body, string field, params string[] values)
    {
        var v = AsString(body[field]);
        if (v is null || !values.Contains(v)) throw Errors.BadRequest($"{field} must be one of {string.Join(", ", values)}");
        return v;
    }

    // A date (midnight UTC) or a date and time with its zone.
    public static DateTimeOffset RequireDate(JsonObject body, string field)
    {
        var v = AsString(body[field]);
        if (v is null || !IsoDate().IsMatch(v) || !DateTimeOffset.TryParse(v, CultureInfo.InvariantCulture,
                DateTimeStyles.AssumeUniversal | DateTimeStyles.AdjustToUniversal, out var date))
            throw Errors.BadRequest($"{field} must be an ISO date");
        return date;
    }

    public static bool Has(JsonObject body, string field) => body[field] is not null;

    // Integer from the query string.
    public static long? QueryInt(JsonObject query, string field, long? dflt, long min, long max = MaxInt)
    {
        if (!query.ContainsKey(field)) return dflt;
        var s = AsString(query[field]);
        var n = s != null && Digits().IsMatch(s) ? double.Parse(s, CultureInfo.InvariantCulture) : double.NaN;
        return RequireInt(new JsonObject { [field] = n }, field, min, max);
    }

    // Query string as an object: a repeated key becomes an array, which no check accepts.
    public static JsonObject Query(HttpRequest req)
    {
        var o = new JsonObject();
        foreach (var (k, v) in req.Query)
            o[k] = v.Count == 1 ? JsonValue.Create(v[0]) : new JsonArray(v.Select(x => (JsonNode?)JsonValue.Create(x)).ToArray());
        return o;
    }

    private static string? AsString(JsonNode? n) =>
        n is JsonValue v && v.GetValueKind() == JsonValueKind.String ? v.GetValue<string>() : null;

    private static double? AsNumber(JsonNode? n)
    {
        if (n is not JsonValue v || v.GetValueKind() != JsonValueKind.Number) return null;
        if (v.TryGetValue<JsonElement>(out var e)) return e.TryGetDouble(out var d) ? d : double.NaN;
        return v.GetValue<double>();
    }

    [GeneratedRegex(@"^[0-9]{4}-[0-9]{2}-[0-9]{2}(T[0-9]{2}:[0-9]{2}(:[0-9]{2}(\.[0-9]+)?)?(Z|[+-][0-9]{2}:[0-9]{2}))?\z")]
    private static partial Regex IsoDate();

    [GeneratedRegex(@"^[0-9]+\z")]
    private static partial Regex Digits();
}
