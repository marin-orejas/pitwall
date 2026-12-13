using PitWall.Data.Races;

namespace PitWall.Tests.Business;

public sealed class FakeRaceDataProvider : IRaceDataProvider
{
    public IReadOnlyList<ScheduledRace> Races { get; set; } = [];

    public IReadOnlyList<SeasonDriver> Drivers { get; set; } = [];

    public Exception? RacesError { get; set; }

    public Exception? DriversError { get; set; }

    public Task<IReadOnlyList<ScheduledRace>> GetRacesAsync(CancellationToken cancellationToken) =>
        RacesError is null
            ? Task.FromResult(Races)
            : Task.FromException<IReadOnlyList<ScheduledRace>>(RacesError);

    public Task<IReadOnlyList<SeasonDriver>> GetDriversAsync(CancellationToken cancellationToken) =>
        DriversError is null
            ? Task.FromResult(Drivers)
            : Task.FromException<IReadOnlyList<SeasonDriver>>(DriversError);
}
