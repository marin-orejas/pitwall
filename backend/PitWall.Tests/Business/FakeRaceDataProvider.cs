using System.Collections.Concurrent;
using PitWall.Data.Races;

namespace PitWall.Tests.Business;

public sealed class FakeRaceDataProvider : IRaceDataProvider
{
    private volatile IReadOnlyList<ScheduledRace> races = [];
    private volatile IReadOnlyList<SeasonDriver> drivers = [];
    private volatile Exception? racesError;
    private volatile Exception? driversError;
    private volatile PublishedResults? results;
    private volatile Exception? resultsError;
    private readonly ConcurrentQueue<(int Season, int Round, string CircuitId)> resultsRequests = new();

    public IReadOnlyList<ScheduledRace> Races { get => races; set => races = value; }

    public IReadOnlyList<SeasonDriver> Drivers { get => drivers; set => drivers = value; }

    public Exception? RacesError { get => racesError; set => racesError = value; }

    public Exception? DriversError { get => driversError; set => driversError = value; }

    public PublishedResults? Results { get => results; set => results = value; }

    public Exception? ResultsError { get => resultsError; set => resultsError = value; }

    public EventCounter RacesCalls { get; } = new();

    public EventCounter ResultsCalls { get; } = new();

    public IReadOnlyList<(int Season, int Round, string CircuitId)> ResultsRequests => [.. resultsRequests];

    public Action? OnResultsRequested { get; set; }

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

    public Task<PublishedResults?> GetResultsAsync(int season, int round, string circuitId, CancellationToken cancellationToken)
    {
        var published = Results;
        var error = ResultsError;
        resultsRequests.Enqueue((season, round, circuitId));
        OnResultsRequested?.Invoke();
        ResultsCalls.Increment();
        return error is null
            ? Task.FromResult(published)
            : Task.FromException<PublishedResults?>(error);
    }
}
