using PitWall.Data.Races;

namespace PitWall.Tests.Business;

public sealed class FakeRaceDataProvider : IRaceDataProvider
{
    private volatile IReadOnlyList<ScheduledRace> races = [];
    private volatile IReadOnlyList<SeasonDriver> drivers = [];
    private volatile Exception? racesError;
    private volatile Exception? driversError;

    public IReadOnlyList<ScheduledRace> Races { get => races; set => races = value; }

    public IReadOnlyList<SeasonDriver> Drivers { get => drivers; set => drivers = value; }

    public Exception? RacesError { get => racesError; set => racesError = value; }

    public Exception? DriversError { get => driversError; set => driversError = value; }

    public EventCounter RacesCalls { get; } = new();

    public Task<IReadOnlyList<ScheduledRace>> GetRacesAsync(CancellationToken cancellationToken)
    {
        RacesCalls.Increment();
        var error = RacesError;
        return error is null
            ? Task.FromResult(Races)
            : Task.FromException<IReadOnlyList<ScheduledRace>>(error);
    }

    public Task<IReadOnlyList<SeasonDriver>> GetDriversAsync(CancellationToken cancellationToken)
    {
        var error = DriversError;
        return error is null
            ? Task.FromResult(Drivers)
            : Task.FromException<IReadOnlyList<SeasonDriver>>(error);
    }
}
