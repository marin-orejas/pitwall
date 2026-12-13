using Microsoft.Extensions.Logging;
using PitWall.Data.Races;

namespace PitWall.Business.Races;

public partial class CalendarSyncService(
    IRaceDataProvider raceData,
    CalendarRepository calendar,
    ILogger<CalendarSyncService> logger)
{
    public async Task SyncAsync(CancellationToken cancellationToken)
    {
        var races = await raceData.GetRacesAsync(cancellationToken);
        var drivers = await raceData.GetDriversAsync(cancellationToken);
        await calendar.SaveAsync(races, drivers, cancellationToken);
        LogSynced(logger, races.Count, drivers.Count);
    }

    [LoggerMessage(Level = LogLevel.Information, Message = "Synced {RaceCount} races and {DriverCount} drivers")]
    private static partial void LogSynced(ILogger logger, int raceCount, int driverCount);
}
