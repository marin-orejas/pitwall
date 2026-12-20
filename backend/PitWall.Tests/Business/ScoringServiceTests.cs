using Microsoft.Data.Sqlite;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Logging.Abstractions;
using PitWall.Business.Scoring;
using PitWall.Data;
using PitWall.Data.Entities;
using PitWall.Data.Predictions;

namespace PitWall.Tests.Business;

public sealed class ScoringServiceTests : IDisposable
{
    private static readonly IScoringRule[] Rules =
        [new PoleRule(), new PodiumPositionRule(), new PodiumDriverRule(), new FullPodiumRule(), new FastestLapRule()];

    private readonly SqliteConnection connection = new("DataSource=:memory:");
    private readonly User ana = NewUser("ana");
    private readonly User ivo = NewUser("ivo");
    private readonly Driver verstappen = NewDriver("max_verstappen");
    private readonly Driver norris = NewDriver("norris");
    private readonly Driver piastri = NewDriver("piastri");
    private readonly Driver antonelli = NewDriver("antonelli");
    private readonly Driver lawson = NewDriver("lawson");
    private readonly Driver lindblad = NewDriver("arvid_lindblad");

    public ScoringServiceTests()
    {
        connection.Open();
        using var db = NewContext();
        db.Database.EnsureCreated();
        db.Users.AddRange(ana, ivo);
        db.Drivers.AddRange(verstappen, norris, piastri, antonelli, lawson, lindblad);
        db.SaveChanges();
    }

    public void Dispose() => connection.Dispose();

    [Fact]
    public async Task EveryPredictionOfRaceWithResultsGetsPointsForEveryRule()
    {
        var vegas = await AddRaceAsync("vegas", antonelli, VegasResults());
        var perfect = await AddPredictionAsync(ana, vegas, antonelli, [verstappen, norris, piastri], lawson);
        var partial = await AddPredictionAsync(ivo, vegas, norris, [verstappen, piastri, antonelli], lawson);

        await ScoreAsync();

        Assert.Equal([3, 15, 0, 5, 2], await ReadPointsAsync(perfect));
        Assert.Equal([0, 5, 2, 0, 2], await ReadPointsAsync(partial));
    }

    [Fact]
    public async Task PolePointsFollowQualifyingWhenAnotherDriverWins()
    {
        var vegas = await AddRaceAsync("vegas", antonelli, VegasResults());
        var pickedPole = await AddPredictionAsync(ana, vegas, antonelli, [verstappen, norris, piastri], lawson);
        var pickedWinner = await AddPredictionAsync(ivo, vegas, verstappen, [verstappen, norris, piastri], lawson);

        await ScoreAsync();

        Assert.Equal([3, 15, 0, 5, 2], await ReadPointsAsync(pickedPole));
        Assert.Equal([0, 15, 0, 5, 2], await ReadPointsAsync(pickedWinner));
    }

    [Fact]
    public async Task RetiredPredictedDriverGivesNoPodiumPoints()
    {
        var vegas = await AddRaceAsync("vegas", antonelli, VegasResults());
        var prediction = await AddPredictionAsync(ana, vegas, antonelli, [verstappen, norris, lindblad], lawson);

        await ScoreAsync();

        Assert.Equal([3, 10, 0, 0, 2], await ReadPointsAsync(prediction));
    }

    [Fact]
    public async Task RaceWithoutFastestLapGivesPointsForTheOtherRules()
    {
        var results = VegasResults();
        results.ForEach(r => r.FastestLapRank = null);
        var vegas = await AddRaceAsync("vegas", antonelli, results);
        var prediction = await AddPredictionAsync(ana, vegas, antonelli, [verstappen, norris, piastri], lawson);

        await ScoreAsync();

        Assert.Equal([3, 15, 0, 5, 0], await ReadPointsAsync(prediction));
    }

    [Fact]
    public async Task SecondRunKeepsTheSameScores()
    {
        var vegas = await AddRaceAsync("vegas", antonelli, VegasResults());
        await AddPredictionAsync(ana, vegas, antonelli, [verstappen, norris, piastri], lawson);
        await AddPredictionAsync(ivo, vegas, norris, [verstappen, piastri, antonelli], lawson);
        await ScoreAsync();
        var first = await ReadScoresAsync();

        await ScoreAsync();

        Assert.Equal(10, first.Count);
        Assert.Equivalent(first, await ReadScoresAsync(), strict: true);
    }

    [Fact]
    public async Task ScoresOnlyPredictionsOfRacesWithResults()
    {
        var vegas = await AddRaceAsync("vegas", antonelli, VegasResults());
        var qatar = await AddRaceAsync("losail", pole: null, []);
        var scored = await AddPredictionAsync(ana, vegas, antonelli, [verstappen, norris, piastri], lawson);
        await AddPredictionAsync(ana, qatar, antonelli, [verstappen, norris, piastri], lawson);

        await ScoreAsync();

        Assert.Equal([scored.Id], (await ReadScoresAsync()).Select(s => s.PredictionId).Distinct());
    }

    [Fact]
    public async Task EachPredictionIsScoredAgainstItsOwnRace()
    {
        var vegas = await AddRaceAsync("vegas", antonelli, VegasResults());
        var qatar = await AddRaceAsync(
            "losail",
            verstappen,
            [Result(norris, 1), Result(verstappen, 2), Result(piastri, 3), Result(antonelli, 4, fastestLapRank: 1)]);
        var forVegas = await AddPredictionAsync(ana, vegas, antonelli, [verstappen, norris, piastri], lawson);
        var forQatar = await AddPredictionAsync(ana, qatar, antonelli, [verstappen, norris, piastri], lawson);

        await ScoreAsync();

        Assert.Equal([3, 15, 0, 5, 2], await ReadPointsAsync(forVegas));
        Assert.Equal([0, 5, 4, 0, 0], await ReadPointsAsync(forQatar));
    }

    private PitWallDbContext NewContext() =>
        new(new DbContextOptionsBuilder<PitWallDbContext>().UseSqlite(connection).Options);

    private async Task ScoreAsync()
    {
        await using var db = NewContext();
        var service = new ScoringService(new ScoreRepository(db), Rules, NullLogger<ScoringService>.Instance);
        await service.ScoreAsync(TestContext.Current.CancellationToken);
    }

    private async Task<List<PredictionScore>> ReadScoresAsync()
    {
        await using var db = NewContext();
        return await db.PredictionScores.AsNoTracking().OrderBy(s => s.Id).ToListAsync(TestContext.Current.CancellationToken);
    }

    private async Task<IEnumerable<int>> ReadPointsAsync(Prediction prediction) =>
        (await ReadScoresAsync()).Where(s => s.PredictionId == prediction.Id).OrderBy(s => s.Rule).Select(s => s.Points);

    private async Task<Race> AddRaceAsync(string circuitId, Driver? pole, List<RaceResult> results)
    {
        var race = new Race
        {
            Season = 2026,
            CircuitId = circuitId,
            Round = 21,
            Name = circuitId,
            CircuitName = circuitId,
            Locality = circuitId,
            Country = circuitId,
            PoleDriverId = pole?.Id,
            Results = results,
        };
        await using var db = NewContext();
        db.Races.Add(race);
        await db.SaveChangesAsync(TestContext.Current.CancellationToken);
        return race;
    }

    private async Task<Prediction> AddPredictionAsync(User user, Race race, Driver pole, Driver[] podium, Driver fastestLap)
    {
        var prediction = new Prediction
        {
            UserId = user.Id,
            RaceId = race.Id,
            PoleDriverId = pole.Id,
            FirstDriverId = podium[0].Id,
            SecondDriverId = podium[1].Id,
            ThirdDriverId = podium[2].Id,
            FastestLapDriverId = fastestLap.Id,
        };
        await using var db = NewContext();
        db.Predictions.Add(prediction);
        await db.SaveChangesAsync(TestContext.Current.CancellationToken);
        return prediction;
    }

    private List<RaceResult> VegasResults() =>
        [
            Result(verstappen, 1),
            Result(norris, 2),
            Result(piastri, 3),
            Result(antonelli, 4),
            Result(lawson, 14, fastestLapRank: 1),
            new RaceResult { DriverId = lindblad.Id, Position = 20, PositionText = "R", Status = "Retired", FastestLapRank = 16 },
        ];

    private static RaceResult Result(Driver driver, int position, int? fastestLapRank = null) =>
        new()
        {
            DriverId = driver.Id,
            Position = position,
            PositionText = $"{position}",
            Status = "Finished",
            FastestLapRank = fastestLapRank,
        };

    private static User NewUser(string uid) =>
        new() { FirebaseUid = uid, CreatedAt = new DateTimeOffset(2026, 3, 1, 12, 0, 0, TimeSpan.Zero) };

    private static Driver NewDriver(string jolpicaId) =>
        new()
        {
            JolpicaId = jolpicaId,
            GivenName = jolpicaId,
            FamilyName = jolpicaId,
            Nationality = "Test",
            IsActive = true,
        };
}
