using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Hosting;
using Microsoft.Extensions.Logging;

namespace PitWall.Business.Races;

public partial class RaceSyncJob(IServiceScopeFactory scopes, TimeProvider timeProvider, ILogger<RaceSyncJob> logger)
    : BackgroundService
{
    public static readonly TimeSpan SyncInterval = TimeSpan.FromDays(1);
    public static readonly TimeSpan CheckInterval = TimeSpan.FromSeconds(30);

    protected override async Task ExecuteAsync(CancellationToken stoppingToken)
    {
        using var timer = new PeriodicTimer(CheckInterval, timeProvider);
        DateTimeOffset? lastSyncAt = null;
        do
        {
            var now = timeProvider.GetUtcNow();
            if (lastSyncAt is null || (now - lastSyncAt.Value).Duration() >= SyncInterval)
            {
                lastSyncAt = now;
                await SyncAsync(stoppingToken);
            }
        }
        while (await WaitForNextCheckAsync(timer, stoppingToken));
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

    private static async Task<bool> WaitForNextCheckAsync(PeriodicTimer timer, CancellationToken stoppingToken)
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
