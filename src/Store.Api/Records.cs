using System.Text.RegularExpressions;
using Npgsql;

namespace Store.Api;

public static partial class Records
{
    // Parses an {id} path parameter; anything that cannot be a record's id is a 404.
    public static long ParseId(string rawId)
    {
        if (!IdPattern().IsMatch(rawId)) throw Errors.NotFound();
        return long.Parse(rawId);
    }

    public static async Task<T> FindById<T>(ISql db, string table, string rawId, string columns = "*") =>
        await db.One<T>($"select {columns} from {table} where id = @id", new { id = ParseId(rawId) })
        ?? throw Errors.NotFound();

    // Loads a record that a request refers to, e.g. Lookup<StoreRow>(db, "stores", 1, "Store").
    // With lock, other transactions cannot change it until this one ends. To avoid deadlocks,
    // always lock in this order: order, buyer, products by id, coupon.
    public static async Task<T> Lookup<T>(ISql db, string table, long id, string label, bool lockRow = false) =>
        await db.One<T>($"select * from {table} where id = @id {(lockRow ? "for update" : "")}", new { id })
        ?? throw Errors.NotFound($"{label} not found");

    public static async Task Remove(ISql db, string table, string rawId, string? inUseMessage = null)
    {
        var id = (await FindById<long?>(db, table, rawId, "id"))!.Value;
        try
        {
            await db.Exec($"delete from {table} where id = @id", new { id });
        }
        catch (PostgresException e) when (e.SqlState == PostgresErrorCodes.ForeignKeyViolation)
        {
            throw Errors.Conflict(inUseMessage ?? "Record is in use");
        }
    }

    [GeneratedRegex(@"^[0-9]{1,15}\z")]
    private static partial Regex IdPattern();
}
