using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Hosting;
using Microsoft.Extensions.Logging;
using PitWall.Business.Scoring;
using PitWall.Data.Entities;

namespace PitWall.Business.Races;

public partial class RaceSyncJob(IServiceScopeFactory scopes, TimeProvider timeProvider, ILogger<RaceSyncJob> logger)
    : BackgroundService
{
    public static readonly TimeSpan SyncInterval = TimeSpan.FromDays(1);
    public static readonly TimeSpan CheckInterval = TimeSpan.FromSeconds(10);
    public static readonly TimeSpan ResultsRetryInterval = TimeSpan.FromHours(1);

    private readonly Dictionary<int, DateTimeOffset> resultsAttempts = [];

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
                await SyncCalendarAsync(stoppingToken);
            }

            await SyncResultsAsync(now, stoppingToken);
            await ScorePredictionsAsync(stoppingToken);
        }
        while (await WaitForNextCheckAsync(timer, stoppingToken));
    }

    private async Task SyncCalendarAsync(CancellationToken stoppingToken)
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

    private async Task SyncResultsAsync(DateTimeOffset now, CancellationToken stoppingToken)
    {
        Race? race = null;
        try
        {
            using var scope = scopes.CreateScope();
            var results = scope.ServiceProvider.GetRequiredService<ResultsSyncService>();
            var recentlyTried = resultsAttempts
                .Where(attempt => (now - attempt.Value).Duration() < ResultsRetryInterval)
                .Select(attempt => attempt.Key)
                .ToList();
            race = await results.FindDueRaceAsync(recentlyTried, stoppingToken);
            if (race is not null)
            {
                resultsAttempts[race.Id] = now;
                await results.SyncAsync(race, stoppingToken);
            }
        }
        catch (Exception exception) when (!stoppingToken.IsCancellationRequested)
        {
            LogResultsSyncFailed(logger, race?.Season, race?.Round, exception);
        }
    }

    private async Task ScorePredictionsAsync(CancellationToken stoppingToken)
    {
        try
        {
            using var scope = scopes.CreateScope();
            await scope.ServiceProvider.GetRequiredService<ScoringService>().ScoreAsync(stoppingToken);
        }
        catch (Exception exception) when (!stoppingToken.IsCancellationRequested)
        {
            LogScoringFailed(logger, exception);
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

    [LoggerMessage(Level = LogLevel.Error, Message = "Results sync of race {Season}/{Round} failed; the same race is tried again after the retry interval")]
    private static partial void LogResultsSyncFailed(ILogger logger, int? season, int? round, Exception exception);

    [LoggerMessage(Level = LogLevel.Error, Message = "Scoring failed; it is tried again at the next check")]
    private static partial void LogScoringFailed(ILogger logger, Exception exception);
}
