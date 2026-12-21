using Store.Api;
using Store.Api.Endpoints;

var databaseUrl = Environment.GetEnvironmentVariable("DATABASE_URL");

// `dotnet run -- reset` deletes all data.
if (args.Contains("reset"))
{
    await using var resetDb = new Db(Db.ConnectionString(databaseUrl));
    await resetDb.Reset();
    return;
}

var builder = WebApplication.CreateBuilder(args);
var port = Environment.GetEnvironmentVariable("PORT") is { Length: > 0 } p ? p : "3000";
builder.WebHost.UseUrls($"http://*:{port}");
builder.Services.ConfigureHttpJsonOptions(o => Json.Configure(o.SerializerOptions));
builder.Services.AddSingleton(_ => new Db(Db.ConnectionString(databaseUrl)));
builder.Services.AddHostedService<OrderExpiryService>();

var app = builder.Build();
await app.Services.GetRequiredService<Db>().CreateTables();

app.Use(Http.HandleErrors);
app.Use(Http.ParseJson);
app.MapStores();
app.MapCategories();
app.MapProducts();
app.MapInventory();
app.MapBuyers();
app.MapPurchases();
app.MapPromotions();
app.MapCoupons();
app.MapOrders();
app.MapTickets();
app.MapReports();
app.MapFallback("{*path}", () => { throw Errors.NotFound("Route not found"); });

app.Lifetime.ApplicationStarted.Register(() => app.Logger.LogInformation("Listening on port {Port}", port));
app.Run();

public partial class Program;
