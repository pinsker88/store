using System.Globalization;
using System.Text.Json;
using System.Text.Json.Nodes;
using System.Text.Json.Serialization;

namespace Store.Api;

public static class Json
{
    public static void Configure(JsonSerializerOptions o)
    {
        o.PropertyNamingPolicy = JsonNamingPolicy.CamelCase;
        o.DefaultIgnoreCondition = JsonIgnoreCondition.Never;
        o.Converters.Add(new UtcDateConverter());
    }

    // JSON body as JSON.parse would read it: a later duplicate key wins over an earlier one.
    public static JsonNode? ToNode(JsonElement e) => e.ValueKind switch
    {
        JsonValueKind.Object => ToObject(e),
        JsonValueKind.Array => new JsonArray(e.EnumerateArray().Select(ToNode).ToArray()),
        JsonValueKind.Null => null,
        _ => JsonValue.Create(e.Clone()),
    };

    private static JsonObject ToObject(JsonElement e)
    {
        var o = new JsonObject();
        foreach (var p in e.EnumerateObject()) o[p.Name] = ToNode(p.Value);
        return o;
    }
}

// Dates are written as JavaScript writes them: UTC with milliseconds, e.g. 2026-01-02T03:04:05.678Z.
public sealed class UtcDateConverter : JsonConverter<DateTime>
{
    public override DateTime Read(ref Utf8JsonReader reader, Type typeToConvert, JsonSerializerOptions options) =>
        DateTime.Parse(reader.GetString()!, CultureInfo.InvariantCulture, DateTimeStyles.AdjustToUniversal);

    public override void Write(Utf8JsonWriter writer, DateTime value, JsonSerializerOptions options)
    {
        var utc = value.Kind == DateTimeKind.Local ? value.ToUniversalTime() : value;
        writer.WriteStringValue(utc.ToString("yyyy-MM-dd'T'HH:mm:ss.fff'Z'", CultureInfo.InvariantCulture));
    }
}
