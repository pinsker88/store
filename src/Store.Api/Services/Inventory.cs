namespace Store.Api.Services;

public static class Inventory
{
    // Every stock change goes through here, so a product's movements always add up to its stock.
    public static async Task ChangeStock(ISql tx, long productId, long change, string reason)
    {
        if (change == 0) return;
        await tx.Exec("update products set stock = stock + @change where id = @productId", new { productId, change });
        await tx.Exec(
            "insert into stock_movements (product_id, change, reason) values (@productId, @change, @reason)",
            new { productId, change, reason });
    }

    // Locks products in id order, so that concurrent requests cannot deadlock.
    public static Task<List<Product>> LockProducts(ISql tx, IEnumerable<long> ids) => tx.Many<Product>(
        "select * from products where id = any(@ids) order by id for update", new { ids = ids.ToArray() });

    // Moves stock to the product with the same SKU in another store, listing it there if needed.
    public static Task<Transfer> Transfer(Db db, long productId, long toStoreId, long quantity) => db.Tx(async tx =>
    {
        var product = await Records.Lookup<Product>(tx, "products", productId, "Product");
        await Records.Lookup<StoreRow>(tx, "stores", toStoreId, "Store");
        if (product.Sku == null) throw Errors.Conflict("Product has no SKU");
        if (product.StoreId == toStoreId) throw Errors.Conflict("Product is already in this store");

        await tx.Exec(
            """
            insert into products (store_id, name, price_cents, stock, sku, category_id, reorder_level)
            values (@toStoreId, @Name, @PriceCents, 0, @Sku, @CategoryId, @ReorderLevel) on conflict (store_id, sku) do nothing
            """,
            new { toStoreId, product.Name, product.PriceCents, product.Sku, product.CategoryId, product.ReorderLevel });
        var targetId = await tx.One<long?>(
            "select id from products where store_id = @toStoreId and sku = @Sku", new { toStoreId, product.Sku });
        var locked = await LockProducts(tx, targetId is { } t ? [productId, t] : [productId]);
        if (locked.Count < 2) throw Errors.NotFound("Product not found");
        if (locked.First(p => p.Id == productId).Stock < quantity) throw Errors.Conflict("Insufficient stock");

        await ChangeStock(tx, productId, -quantity, "TRANSFER_OUT");
        await ChangeStock(tx, targetId!.Value, quantity, "TRANSFER_IN");
        return new Transfer(
            await Records.Lookup<Product>(tx, "products", productId, "Product"),
            await Records.Lookup<Product>(tx, "products", targetId.Value, "Product"));
    });
}
