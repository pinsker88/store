using System.Data;
using System.Text.RegularExpressions;
using Dapper;
using Npgsql;

namespace Store.Api;

// Queries on the pool or on one transaction's connection. Columns map to properties by name,
// so store_id fills StoreId.
public interface ISql
{
    Task<List<T>> Many<T>(string sql, object? param = null);
    Task<T?> One<T>(string sql, object? param = null);
    Task Exec(string sql, object? param = null);
    Task<T> Insert<T>(string table, IDictionary<string, object?> data, string columns = "*");
    Task<T> Update<T>(string table, long id, IDictionary<string, object?> data, string columns = "*");
}

public sealed partial class Session(NpgsqlConnection conn, NpgsqlTransaction? tx) : ISql
{
    public static string ToSnake(string name) => UpperLetter().Replace(name, m => "_" + m.Value.ToLowerInvariant());

    public async Task<List<T>> Many<T>(string sql, object? param = null) =>
        (await conn.QueryAsync<T>(sql, param, tx)).AsList();

    public Task<T?> One<T>(string sql, object? param = null) =>
        conn.QueryFirstOrDefaultAsync<T>(sql, param, tx);

    public Task Exec(string sql, object? param = null) => conn.ExecuteAsync(sql, param, tx);

    public async Task<T> Insert<T>(string table, IDictionary<string, object?> data, string columns = "*")
    {
        var keys = data.Keys.ToList();
        var sql = $"insert into {table} ({string.Join(", ", keys.Select(ToSnake))}) " +
                  $"values ({string.Join(", ", keys.Select((_, i) => $"@p{i}"))}) returning {columns}";
        return (await One<T>(sql, Params(data.Values)))!;
    }

    public async Task<T> Update<T>(string table, long id, IDictionary<string, object?> data, string columns = "*")
    {
        var sets = data.Keys.Select((k, i) => $"{ToSnake(k)} = @p{i}");
        var param = Params(data.Values);
        param.Add("id", id);
        return (await One<T>($"update {table} set {string.Join(", ", sets)} where id = @id returning {columns}", param))!;
    }

    private static DynamicParameters Params(IEnumerable<object?> values)
    {
        var p = new DynamicParameters();
        var i = 0;
        foreach (var v in values) p.Add($"p{i++}", v);
        return p;
    }

    [GeneratedRegex("[A-Z]")]
    private static partial Regex UpperLetter();
}

public sealed class Db : ISql, IAsyncDisposable
{
    private readonly NpgsqlDataSource _source;

    static Db() => DefaultTypeMap.MatchNamesWithUnderscores = true;

    public Db(string connectionString) => _source = NpgsqlDataSource.Create(connectionString);

    // DATABASE_URL may be a postgres:// URL or an Npgsql connection string.
    public static string ConnectionString(string? url, string? searchPath = null)
    {
        url = string.IsNullOrEmpty(url) ? "postgres://store:store@localhost:5432/store" : url;
        var b = new NpgsqlConnectionStringBuilder();
        if (url.StartsWith("postgres://") || url.StartsWith("postgresql://"))
        {
            var uri = new Uri(url);
            var user = uri.UserInfo.Split(':', 2);
            b.Host = uri.Host;
            b.Port = uri.Port > 0 ? uri.Port : 5432;
            b.Database = Uri.UnescapeDataString(uri.AbsolutePath.TrimStart('/'));
            b.Username = Uri.UnescapeDataString(user[0]);
            if (user.Length > 1) b.Password = Uri.UnescapeDataString(user[1]);
        }
        else
        {
            b.ConnectionString = url;
        }
        if (searchPath != null) b.SearchPath = searchPath;
        return b.ConnectionString;
    }

    private async Task<T> Run<T>(Func<Session, Task<T>> fn)
    {
        await using var conn = await _source.OpenConnectionAsync();
        return await fn(new Session(conn, null));
    }

    public Task<List<T>> Many<T>(string sql, object? param = null) => Run(s => s.Many<T>(sql, param));
    public Task<T?> One<T>(string sql, object? param = null) => Run(s => s.One<T>(sql, param));
    public Task Exec(string sql, object? param = null) => Run(async s => { await s.Exec(sql, param); return 0; });
    public Task<T> Insert<T>(string table, IDictionary<string, object?> data, string columns = "*") =>
        Run(s => s.Insert<T>(table, data, columns));
    public Task<T> Update<T>(string table, long id, IDictionary<string, object?> data, string columns = "*") =>
        Run(s => s.Update<T>(table, id, data, columns));

    // Runs fn in one transaction: committed if it returns, rolled back if it throws.
    public async Task<T> Tx<T>(Func<ISql, Task<T>> fn)
    {
        await using var conn = await _source.OpenConnectionAsync();
        await using var tx = await conn.BeginTransactionAsync(IsolationLevel.ReadCommitted);
        var result = await fn(new Session(conn, tx));
        await tx.CommitAsync();
        return result;
    }

    public Task Tx(Func<ISql, Task> fn) => Tx(async s => { await fn(s); return 0; });

    public async Task CreateTables()
    {
        await using var stream = typeof(Db).Assembly.GetManifestResourceStream("schema.sql")!;
        using var reader = new StreamReader(stream);
        await Exec(await reader.ReadToEndAsync());
    }

    // Deletes all data in the schema.
    public async Task Reset(string schema = "public")
    {
        await Exec($"drop schema if exists {schema} cascade; create schema {schema}");
        await CreateTables();
    }

    public ValueTask DisposeAsync() => _source.DisposeAsync();
}
