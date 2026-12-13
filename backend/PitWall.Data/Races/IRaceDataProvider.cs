namespace PitWall.Data.Races;

public interface IRaceDataProvider
{
    Task<IReadOnlyList<ScheduledRace>> GetRacesAsync(CancellationToken cancellationToken);

    Task<IReadOnlyList<SeasonDriver>> GetDriversAsync(CancellationToken cancellationToken);
}
