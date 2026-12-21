using System.Text.Json.Nodes;

namespace Store.Api.Tests;

public class ApiTests(StoreFactory factory) : AppTest(factory)
{
    [Fact]
    public async Task StoresCrudAndListingProducts()
    {
        var r = await Call("POST", "/stores", new { name = "A", location = "B" });
        Assert.Equal(201, r.Status);
        AssertJson("""{ "id": 1, "name": "A", "location": "B" }""", r.Body);
        Assert.Single((await Get("/stores")).AsArray());
        Assert.Equal(200, (await Call("GET", "/stores/1")).Status);
        r = await Call("PUT", "/stores/1", new { name = "C", location = "D" });
        AssertJson("""{ "id": 1, "name": "C", "location": "D" }""", r.Body);
        await MkProduct(1);
        Assert.Single((await Get("/stores/1/products")).AsArray());
        Assert.Equal(404, (await Call("GET", "/stores/99/products")).Status);
        Assert.Equal(409, (await Call("DELETE", "/stores/1")).Status);
        var s2 = await Call("POST", "/stores", new { name = "E", location = "F" });
        Assert.Equal(204, (await Call("DELETE", $"/stores/{N(s2.Body!["id"])}")).Status);
        Assert.Equal(404, (await Call("GET", $"/stores/{N(s2.Body!["id"])}")).Status);
    }

    [Fact]
    public async Task ProductsCrudStoreIdNotEditable()
    {
        var s = await MkStore();
        var p = await MkProduct(N(s["id"]));
        Assert.Equal(N(s["id"]), N(p["storeId"]));
        Assert.Equal(200, (await Call("GET", $"/products/{N(p["id"])}")).Status);
        Assert.Single((await Get("/products")).AsArray());
        var s2 = await Call("POST", "/stores", new { name = "Z", location = "Y" });
        var r = await Call("PUT", $"/products/{N(p["id"])}", new
        {
            storeId = N(s2.Body!["id"]), name = "Pencil", priceCents = 99, stock = 3,
        });
        Assert.Equal(200, r.Status);
        var expected = p.DeepClone().AsObject();
        expected["name"] = "Pencil";
        expected["priceCents"] = 99;
        expected["stock"] = 3;
        Assert.True(JsonNode.DeepEquals(expected, r.Body));
        Assert.Equal(204, (await Call("DELETE", $"/products/{N(p["id"])}")).Status);
        Assert.Equal(404, (await Call("GET", $"/products/{N(p["id"])}")).Status);
    }

    [Fact]
    public async Task ProductValidation400ForBadInput404ForUnknownStore()
    {
        var s = await MkStore();
        var good = new Dictionary<string, object?> { ["storeId"] = N(s["id"]), ["name"] = "P", ["priceCents"] = 1, ["stock"] = 1 };
        Dictionary<string, object?>[] bad =
        [
            With(good, new { name = "" }),
            With(good, new { priceCents = -1 }),
            With(good, new { priceCents = 1.5 }),
            With(good, new { stock = "3" }),
            Without(good, "storeId"),
            With(good, new { storeId = "x" }),
        ];
        foreach (var b in bad) Assert.Equal(400, (await Call("POST", "/products", b)).Status);
        Assert.Equal(404, (await Call("POST", "/products", With(good, new { storeId = 999 }))).Status);
    }

    [Fact]
    public async Task BuyersCrudDefaultBalancePurchasesListing()
    {
        var r = await Call("POST", "/buyers", new { name = "Bob", email = "bob@x.com" });
        Assert.Equal(201, r.Status);
        Assert.Equal(0, N(r.Body!["balanceCents"]));
        var id = N(r.Body!["id"]);
        Assert.Single((await Get("/buyers")).AsArray());
        Assert.Equal(200, (await Call("GET", $"/buyers/{id}")).Status);
        r = await Call("PUT", $"/buyers/{id}", new { name = "Bobby", email = "bob@x.com", balanceCents = 5 });
        Assert.Equal(200, r.Status); // PUT with own email is not a duplicate
        AssertJson($$"""{ "id": {{id}}, "name": "Bobby", "email": "bob@x.com", "balanceCents": 5 }""", r.Body);
        Assert.Empty((await Get($"/buyers/{id}/purchases")).AsArray());
        Assert.Equal(404, (await Call("GET", "/buyers/99/purchases")).Status);
        Assert.Equal(204, (await Call("DELETE", $"/buyers/{id}")).Status);
        Assert.Equal(404, (await Call("GET", $"/buyers/{id}")).Status);
    }

    [Fact]
    public async Task DuplicateBuyerEmailIs409IgnoringCase()
    {
        await MkBuyer(new { email = "dup@x.com" });
        var r = await Call("POST", "/buyers", new { name = "B", email = "DUP@x.com" });
        Assert.Equal(409, r.Status);
        var other = await MkBuyer(new { email = "other@x.com" });
        r = await Call("PUT", $"/buyers/{N(other["id"])}", new { name = "B", email = "Dup@X.com", balanceCents = 0 });
        Assert.Equal(409, r.Status);
    }

    [Fact]
    public async Task SuccessfulPurchaseUpdatesStockAndBalance()
    {
        var s = await MkStore();
        var p = await MkProduct(N(s["id"]));
        var b = await MkBuyer();
        var r = await Call("POST", "/purchases", new { buyerId = N(b["id"]), productId = N(p["id"]), quantity = 3 });
        Assert.Equal(201, r.Status);
        Assert.Equal(N(s["id"]), N(r.Body!["storeId"]));
        Assert.Equal(150, N(r.Body!["unitPriceCents"]));
        Assert.Equal(450, N(r.Body!["totalCents"]));
        Assert.True(DateTime.TryParse(S(r.Body!["createdAt"]), out _));
        Assert.Equal(7, N((await Get($"/products/{N(p["id"])}"))["stock"]));
        Assert.Equal(550, N((await Get($"/buyers/{N(b["id"])}"))["balanceCents"]));
        Assert.Equal(200, (await Call("GET", $"/purchases/{N(r.Body!["id"])}")).Status);
        Assert.Single((await Get("/purchases")).AsArray());
        Assert.Single((await Get($"/buyers/{N(b["id"])}/purchases")).AsArray());
    }

    [Fact]
    public async Task InsufficientStockAndBalanceChangeNothing()
    {
        var s = await MkStore();
        var p = await MkProduct(N(s["id"]), new { stock = 2 });
        var b = await MkBuyer(new { balanceCents = 200 });
        var r = await Call("POST", "/purchases", new { buyerId = N(b["id"]), productId = N(p["id"]), quantity = 3 });
        Assert.Equal(409, r.Status);
        r = await Call("POST", "/purchases", new { buyerId = N(b["id"]), productId = N(p["id"]), quantity = 2 });
        Assert.Equal(409, r.Status); // total 300 > balance 200
        Assert.Equal(2, N((await Get($"/products/{N(p["id"])}"))["stock"]));
        Assert.Equal(200, N((await Get($"/buyers/{N(b["id"])}"))["balanceCents"]));
        Assert.Empty((await Get("/purchases")).AsArray());
    }

    [Fact]
    public async Task PurchaseValidation400ForBadInput404ForUnknownReferences()
    {
        var s = await MkStore();
        var p = await MkProduct(N(s["id"]));
        var b = await MkBuyer();
        var good = new Dictionary<string, object?> { ["buyerId"] = N(b["id"]), ["productId"] = N(p["id"]), ["quantity"] = 1 };
        Dictionary<string, object?>[] bad =
        [
            With(good, new { quantity = 0 }),
            With(good, new { quantity = 1.5 }),
            With(good, new { quantity = "1" }),
            Without(good, "buyerId"),
            With(good, new { productId = "x" }),
        ];
        foreach (var x in bad) Assert.Equal(400, (await Call("POST", "/purchases", x)).Status);
        Assert.Equal(404, (await Call("POST", "/purchases", With(good, new { buyerId = 999 }))).Status);
        Assert.Equal(404, (await Call("POST", "/purchases", With(good, new { productId = 999 }))).Status);
    }

    [Fact]
    public async Task DeletesBlockedWhenPurchasesExist()
    {
        var s = await MkStore();
        var p = await MkProduct(N(s["id"]));
        var b = await MkBuyer();
        await Call("POST", "/purchases", new { buyerId = N(b["id"]), productId = N(p["id"]), quantity = 1 });
        Assert.Equal(409, (await Call("DELETE", $"/products/{N(p["id"])}")).Status);
        Assert.Equal(409, (await Call("DELETE", $"/buyers/{N(b["id"])}")).Status);
        Assert.Equal(409, (await Call("DELETE", $"/stores/{N(s["id"])}")).Status);
    }

    [Fact]
    public async Task InvalidInputOnStoresAndBuyersReturns400WithErrorBody()
    {
        var r = await Call("POST", "/stores", new { name = "  ", location = "x" });
        Assert.Equal(400, r.Status);
        Assert.IsType<string>(S(r.Body!["error"]));
        Assert.Equal(400, (await Call("POST", "/buyers", new { name = "A", email = "a@x.com", balanceCents = -5 })).Status);
        Assert.Equal(400, (await Call("POST", "/buyers", new { name = "A", email = 5 })).Status);
        Assert.Equal(400, (await Call("POST", "/buyers", new { name = "A", email = "a@x.com", balanceCents = (int?)null })).Status);
    }

    [Fact]
    public async Task MalformedMissingAndNonObjectBodiesGive400()
    {
        var r = await Call("POST", "/stores", raw: "{bad");
        Assert.Equal(400, r.Status);
        Assert.IsType<string>(S(r.Body!["error"]));
        Assert.Equal(400, (await Call("POST", "/stores")).Status); // no body
        Assert.Equal(400, (await Call("POST", "/stores", raw: "[1]")).Status);
        Assert.Equal(400, (await Call("POST", "/stores", raw: "\"str\"")).Status);
        Assert.Equal(400, (await Call("POST", "/buyers", raw: "null")).Status);
        Assert.Equal(400, (await Call("POST", "/purchases")).Status);
        Assert.Equal(404, (await Call("PUT", "/stores/1")).Status); // unknown id wins, no crash
    }

    [Fact]
    public async Task NotFoundForUnknownIdsNonIntegerIdsAndUnknownRoutes()
    {
        foreach (var path in new[] { "/stores/99", "/stores/abc", "/stores/1.5", "/products/99", "/buyers/-1", "/purchases/99", "/nope" })
        {
            var r = await Call("GET", path);
            Assert.Equal(404, r.Status);
            Assert.IsType<string>(S(r.Body!["error"]));
        }
        Assert.Equal(404, (await Call("DELETE", "/stores/abc")).Status);
    }

    [Fact]
    public async Task PutBuyersRequiresBalanceCentsAndLeavesTheBuyerUnchangedOtherwise()
    {
        var b = await MkBuyer(new { balanceCents = 500 });
        var r = await Call("PUT", $"/buyers/{N(b["id"])}", new { name = "New", email = "new@x.com" });
        Assert.Equal(400, r.Status);
        Assert.True(JsonNode.DeepEquals(b, await Get($"/buyers/{N(b["id"])}")));
    }

    private static Dictionary<string, object?> Without(Dictionary<string, object?> fields, string key)
    {
        var result = new Dictionary<string, object?>(fields);
        result.Remove(key);
        return result;
    }
}
