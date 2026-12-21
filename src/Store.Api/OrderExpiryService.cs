using Store.Api.Services;

namespace Store.Api;

// Releases unpaid orders once a minute.
public sealed class OrderExpiryService(Db db, ILogger<OrderExpiryService> log) : BackgroundService
{
    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        using var timer = new PeriodicTimer(TimeSpan.FromMinutes(1));
        while (await timer.WaitForNextTickAsync(stoppingToken))
        {
            try
            {
                await Orders.ExpireOrders(db);
            }
            catch (Exception e)
            {
                log.LogError(e, "Expiring orders failed");
            }
        }
    }
}
