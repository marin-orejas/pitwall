using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Hosting;
using Microsoft.Extensions.Logging;

namespace PitWall.Business.Races;

public partial class RaceSyncJob(IServiceScopeFactory scopes, TimeProvider timeProvider, ILogger<RaceSyncJob> logger)
    : BackgroundService
{
    public static readonly TimeSpan SyncInterval = TimeSpan.FromDays(1);

    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        using var timer = new PeriodicTimer(SyncInterval, timeProvider);
        do
        {
            await SyncAsync(stoppingToken);
        }
        while (await WaitForNextSyncAsync(timer, stoppingToken));
    }

    private async Task SyncAsync(CancellationToken stoppingToken)
    {
        try
        {
            using var scope = scopes.CreateScope();
            await scope.ServiceProvider.GetRequiredService<CalendarSyncService>().SyncAsync(stoppingToken);
        }
        catch (Exception exception) when (!stoppingToken.IsCancellationRequested)
        {
            LogSyncFailed(logger, exception);
        }
    }

    private static async Task<bool> WaitForNextSyncAsync(PeriodicTimer timer, CancellationToken stoppingToken)
    {
        try
        {
            return await timer.WaitForNextTickAsync(stoppingToken);
        }
        catch (OperationCanceledException) when (stoppingToken.IsCancellationRequested)
        {
            return false;
        }
    }

    [LoggerMessage(Level = LogLevel.Error, Message = "Race calendar sync failed; the next sync runs at the next interval")]
    private static partial void LogSyncFailed(ILogger logger, Exception exception);
}
