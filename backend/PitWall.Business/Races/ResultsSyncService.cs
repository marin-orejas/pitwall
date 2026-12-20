using Microsoft.Extensions.Logging;
using PitWall.Data.Entities;
using PitWall.Data.Races;

namespace PitWall.Business.Races;

public partial class ResultsSyncService(
    IRaceDataProvider raceData,
    ResultsRepository results,
    TimeProvider timeProvider,
    ILogger<ResultsSyncService> logger)
{
    public static readonly TimeSpan ResultsDelay = TimeSpan.FromHours(3);

    public async Task<Race?> FindDueRaceAsync(IReadOnlyCollection<int> skippedRaceIds, CancellationToken cancellationToken)
    {
        var latestStart = timeProvider.GetUtcNow() - ResultsDelay;
        var races = await results.GetRacesWithoutResultsAsync(cancellationToken);
        return races
            .Where(race => race.StartOf(SessionType.Race) < latestStart && !skippedRaceIds.Contains(race.Id))
            .MinBy(race => race.StartOf(SessionType.Race));
    }

    public async Task SyncAsync(Race race, CancellationToken cancellationToken)
    {
        var published = await raceData.GetResultsAsync(race.Season, race.Round, race.CircuitId, cancellationToken);
        if (published is null)
        {
            LogNotPublished(logger, race.Season, race.Round);
            return;
        }

        await results.SaveAsync(race.Id, published, cancellationToken);
        LogSynced(logger, race.Season, race.Round, published.Drivers.Count);
    }

    [LoggerMessage(Level = LogLevel.Information, Message = "Results of race {Season}/{Round} are not published yet")]
    private static partial void LogNotPublished(ILogger logger, int season, int round);

    [LoggerMessage(Level = LogLevel.Information, Message = "Saved results of race {Season}/{Round} for {DriverCount} drivers")]
    private static partial void LogSynced(ILogger logger, int season, int round, int driverCount);
}
