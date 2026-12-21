using System.Net.Http.Headers;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.DependencyInjection.Extensions;
using Microsoft.Extensions.Hosting;

namespace Store.Api.Tests;

// The app on a test server, working in its own schema so tests never touch the app's data.
public sealed class StoreFactory : WebApplicationFactory<Program>, IAsyncLifetime
{
    public static readonly string Schema = $"test_{Environment.ProcessId}";

    public Db Db { get; } = new(Db.ConnectionString(Environment.GetEnvironmentVariable("DATABASE_URL"), Schema));

    protected override void ConfigureWebHost(IWebHostBuilder builder) => builder.ConfigureServices(services =>
    {
        services.RemoveAll<Db>();
        services.AddSingleton(Db);
        // Tests expire orders themselves.
        services.RemoveAll<IHostedService>();
    });

    public Task InitializeAsync() => Db.Reset(Schema);

    async Task IAsyncLifetime.DisposeAsync()
    {
        await Db.Exec($"drop schema if exists {Schema} cascade");
        await base.DisposeAsync();
        await Db.DisposeAsync();
    }
}

[CollectionDefinition("db")]
public class DbCollection : ICollectionFixture<StoreFactory>;

public record Response(int Status, JsonNode? Body);

// Each test starts from empty tables, so ids start at 1.
[Collection("db")]
public abstract class AppTest(StoreFactory factory) : IAsyncLifetime
{
    private readonly HttpClient _client = factory.CreateClient();

    protected Db Db => factory.Db;

    public Task InitializeAsync() => Db.Reset(StoreFactory.Schema);

    public Task DisposeAsync()
    {
        _client.Dispose();
        return Task.CompletedTask;
    }

    // Sends body as JSON, or raw as it is with a JSON content type.
    protected async Task<Response> Call(string method, string path, object? body = null, string? raw = null)
    {
        using var req = new HttpRequestMessage(new HttpMethod(method), path);
        if (raw != null || body != null)
        {
            req.Content = new StringContent(raw ?? JsonSerializer.Serialize(body), Encoding.UTF8);
            req.Content.Headers.ContentType = new MediaTypeHeaderValue("application/json");
        }
        using var res = await _client.SendAsync(req);
        var text = await res.Content.ReadAsStringAsync();
        return new Response((int)res.StatusCode, text.Length > 0 ? JsonNode.Parse(text) : null);
    }

    protected async Task<JsonNode> Get(string path) => (await Call("GET", path)).Body!;

    protected static Dictionary<string, object?> With(Dictionary<string, object?> fields, object? over)
    {
        var result = new Dictionary<string, object?>(fields);
        if (over is Dictionary<string, object?> d)
            foreach (var (k, v) in d) result[k] = v;
        else if (over != null)
            foreach (var p in over.GetType().GetProperties()) result[p.Name] = p.GetValue(over);
        return result;
    }

    protected async Task<JsonNode> MkStore() => (await Call("POST", "/stores", new { name = "Main", location = "Town" })).Body!;

    protected async Task<JsonNode> MkProduct(long storeId, object? over = null) => (await Call("POST", "/products",
        With(new() { ["storeId"] = storeId, ["name"] = "Pen", ["priceCents"] = 150, ["stock"] = 10 }, over))).Body!;

    protected async Task<JsonNode> MkBuyer(object? over = null) => (await Call("POST", "/buyers",
        With(new() { ["name"] = "Ann", ["email"] = "ann@x.com", ["balanceCents"] = 1000 }, over))).Body!;

    protected static long N(JsonNode? node) => node!.GetValue<long>();
    protected static string S(JsonNode? node) => node!.GetValue<string>();

    protected static void AssertJson(string expected, JsonNode? actual) =>
        Assert.True(JsonNode.DeepEquals(JsonNode.Parse(expected), actual), $"expected {expected}\nactual   {actual?.ToJsonString()}");
}
