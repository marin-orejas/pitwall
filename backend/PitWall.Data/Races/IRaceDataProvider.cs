namespace PitWall.Data.Races;

public interface IRaceDataProvider
{
    Task<IReadOnlyList<ScheduledRace>> GetRacesAsync(CancellationToken cancellationToken);

    Task<IReadOnlyList<SeasonDriver>> GetDriversAsync(CancellationToken cancellationToken);

    Task<PublishedResults?> GetResultsAsync(int season, int round, string circuitId, CancellationToken cancellationToken);
}
