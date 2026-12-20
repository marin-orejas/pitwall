using Microsoft.Data.Sqlite;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Logging.Abstractions;
using Microsoft.Extensions.Time.Testing;
using PitWall.Business.Races;
using PitWall.Data;
using PitWall.Data.Entities;
using PitWall.Data.Races;

namespace PitWall.Tests.Business;

public sealed class ResultsSyncServiceTests : IDisposable
{
    private static readonly DateTimeOffset QatarStart = Utc(2026, 11, 29, 16, 0);
    private static readonly DateTimeOffset LasVegasStart = Utc(2026, 11, 22, 4, 0);

    private static readonly SeasonDriver Albon = new("albon", 23, "ALB", "Alexander", "Albon", "Thai");
    private static readonly SeasonDriver Antonelli = new("antonelli", 12, "ANT", "Andrea Kimi", "Antonelli", "Italian");
    private static readonly SeasonDriver Lawson = new("lawson", 30, "LAW", "Liam", "Lawson", "New Zealander");
    private static readonly SeasonDriver Lindblad = new("arvid_lindblad", 41, "LIN", "Arvid", "Lindblad", "British");
    private static readonly SeasonDriver Verstappen = new("max_verstappen", 3, "VER", "Max", "Verstappen", "Dutch");

    private static readonly PublishedResults LasVegasResults = new(
        Antonelli,
        [
            new DriverResult(Verstappen, 1, "1", "Finished", 9),
            new DriverResult(Antonelli, 4, "4", "Finished", 6),
            new DriverResult(Lawson, 14, "14", "Finished", 1),
            new DriverResult(Lindblad, 20, "R", "Retired", 16),
            new DriverResult(Albon, 22, "W", "Did not start", null),
        ]);

    private readonly SqliteConnection connection = new("DataSource=:memory:");
    private readonly FakeRaceDataProvider provider = new();
    private readonly FakeTimeProvider clock = new(Utc(2026, 12, 13, 3, 0));

    public ResultsSyncServiceTests()
    {
        connection.Open();
        using var db = NewContext();
        db.Database.EnsureCreated();
    }

    public void Dispose() => connection.Dispose();

    [Fact]
    public async Task RaceIsDueOnlyMoreThanThreeHoursAfterItsStart()
    {
        await AddRaceAsync("vegas", LasVegasStart);
        clock.AdjustTime(LasVegasStart.AddHours(3));
        var atThreeHours = await FindDueRaceAsync();
        clock.Advance(TimeSpan.FromSeconds(1));

        var afterThreeHours = await FindDueRaceAsync();

        Assert.Null(atThreeHours);
        Assert.Equal("vegas", afterThreeHours?.CircuitId);
    }

    [Fact]
    public async Task ReturnsDueRaceWithTheEarliestStart()
    {
        await AddRaceAsync("losail", QatarStart);
        await AddRaceAsync("vegas", LasVegasStart);

        var due = await FindDueRaceAsync();

        Assert.Equal("vegas", due?.CircuitId);
    }

    [Fact]
    public async Task DoesNotReturnSkippedRace()
    {
        var skipped = await AddRaceAsync("vegas", LasVegasStart);
        await AddRaceAsync("losail", QatarStart);

        var due = await FindDueRaceAsync(skipped.Id);

        Assert.Equal("losail", due?.CircuitId);
    }

    [Fact]
    public async Task DoesNotReturnCancelledRace()
    {
        await AddRaceAsync("vegas", LasVegasStart, isCancelled: true);
        await AddRaceAsync("losail", QatarStart);

        var due = await FindDueRaceAsync();

        Assert.Equal("losail", due?.CircuitId);
    }

    [Fact]
    public async Task DoesNotReturnRaceWithoutRaceSession()
    {
        await AddRaceAsync("vegas", raceStart: null);
        await AddRaceAsync("losail", QatarStart);

        var due = await FindDueRaceAsync();

        Assert.Equal("losail", due?.CircuitId);
    }

    [Fact]
    public async Task DoesNotReturnRaceAfterItsResultsAreSaved()
    {
        await AddRaceAsync("vegas", LasVegasStart);
        await AddRaceAsync("losail", QatarStart);
        provider.Results = LasVegasResults;
        var first = await FindDueRaceAsync();
        Assert.Equal("vegas", first?.CircuitId);
        await SyncAsync(first!);

        var next = await FindDueRaceAsync();

        Assert.Equal("losail", next?.CircuitId);
    }

    [Fact]
    public async Task SavesPoleFromQualifyingWhenAnotherDriverWins()
    {
        var race = await AddRaceAsync("vegas", LasVegasStart);
        provider.Results = LasVegasResults;

        await SyncAsync(race);

        var saved = await ReadRaceAsync(race.Id);
        Assert.Equal("antonelli", saved.PoleDriver?.JolpicaId);
        Assert.Equal("max_verstappen", saved.Results.Single(r => r.Position == 1).Driver?.JolpicaId);
    }

    [Fact]
    public async Task SavesResultOfEveryDriverWithRetiredAndUnclassified()
    {
        var race = await AddRaceAsync("vegas", LasVegasStart);
        provider.Results = LasVegasResults;

        await SyncAsync(race);

        await AssertRaceHoldsAsync(race.Id, LasVegasResults);
    }

    [Fact]
    public async Task UsesSavedDriversWithoutChangingThem()
    {
        var race = await AddRaceAsync("vegas", LasVegasStart);
        await AddDriverAsync(Antonelli, isActive: true);
        await AddDriverAsync(Verstappen, isActive: false);
        var before = await ReadDriversAsync();
        var renumbered = Verstappen with { PermanentNumber = 33, Code = "MVE", FamilyName = "Verstappen Jr" };
        provider.Results = new(
            Antonelli with { PermanentNumber = 99 },
            [new DriverResult(renumbered, 1, "1", "Finished", 9)]);

        await SyncAsync(race);

        var saved = await ReadRaceAsync(race.Id);
        Assert.Equal(before["antonelli"].Id, saved.PoleDriverId);
        Assert.Equal(before["max_verstappen"].Id, Assert.Single(saved.Results).DriverId);
        Assert.Equivalent(before, await ReadDriversAsync(), strict: true);
    }

    [Fact]
    public async Task AddsMissingDriverFromResultsAsInactive()
    {
        var race = await AddRaceAsync("vegas", LasVegasStart);
        await AddDriverAsync(Antonelli, isActive: true);
        provider.Results = new(Antonelli, [new DriverResult(Lindblad, 20, "R", "Retired", 16)]);

        await SyncAsync(race);

        await AssertInactiveDriverAsync(Lindblad);
    }

    [Fact]
    public async Task AddsMissingPoleDriverAsInactive()
    {
        var race = await AddRaceAsync("vegas", LasVegasStart);
        await AddDriverAsync(Verstappen, isActive: true);
        provider.Results = new(Antonelli, [new DriverResult(Verstappen, 1, "1", "Finished", 9)]);

        await SyncAsync(race);

        await AssertInactiveDriverAsync(Antonelli);
    }

    [Fact]
    public async Task AddsMissingDriverOnceWhenOnPoleAndInResults()
    {
        var race = await AddRaceAsync("vegas", LasVegasStart);
        provider.Results = new(Antonelli, [new DriverResult(Antonelli, 4, "4", "Finished", 6)]);

        await SyncAsync(race);

        var driver = Assert.Single(await ReadDriversAsync()).Value;
        var saved = await ReadRaceAsync(race.Id);
        Assert.Equal(driver.Id, saved.PoleDriverId);
        Assert.Equal(driver.Id, Assert.Single(saved.Results).DriverId);
    }

    [Fact]
    public async Task SavesNothingAndRaceStaysDueWhenResultsAreNotPublished()
    {
        var race = await AddRaceAsync("vegas", LasVegasStart);
        provider.Results = null;

        await SyncAsync(race);

        await AssertNothingSavedAndStillDueAsync(race);
    }

    [Fact]
    public async Task ThrowsAndSavesNothingWhenResultsCallFails()
    {
        var race = await AddRaceAsync("vegas", LasVegasStart);
        var error = new HttpRequestException("Jolpica returned 503");
        provider.ResultsError = error;

        var thrown = await Assert.ThrowsAsync<HttpRequestException>(() => SyncAsync(race));

        Assert.Same(error, thrown);
        await AssertNothingSavedAndStillDueAsync(race);
    }

    [Fact]
    public async Task SecondSyncOfSameRaceCreatesNoDuplicates()
    {
        var race = await AddRaceAsync("vegas", LasVegasStart);
        provider.Results = LasVegasResults;
        await SyncAsync(race);

        await SyncAsync(race);

        await AssertRaceHoldsAsync(race.Id, LasVegasResults);
        Assert.Equal(5, (await ReadDriversAsync()).Count);
    }

    [Fact]
    public async Task SecondSyncOfSameRaceKeepsValuesOfSecondResponse()
    {
        var race = await AddRaceAsync("vegas", LasVegasStart);
        provider.Results = LasVegasResults;
        await SyncAsync(race);
        var corrected = new PublishedResults(
            Verstappen,
            [
                new DriverResult(Antonelli, 1, "1", "Finished", 1),
                new DriverResult(Lawson, 13, "13", "Finished", 2),
                new DriverResult(Verstappen, 22, "D", "Disqualified", null),
            ]);
        provider.Results = corrected;

        await SyncAsync(race);

        await AssertRaceHoldsAsync(race.Id, corrected);
    }

    private PitWallDbContext NewContext() =>
        new(new DbContextOptionsBuilder<PitWallDbContext>().UseSqlite(connection).Options);

    private ResultsSyncService NewService(PitWallDbContext db) =>
        new(provider, new ResultsRepository(db), clock, NullLogger<ResultsSyncService>.Instance);

    private async Task<Race?> FindDueRaceAsync(params int[] skippedRaceIds)
    {
        await using var db = NewContext();
        return await NewService(db).FindDueRaceAsync(skippedRaceIds, TestContext.Current.CancellationToken);
    }

    private async Task SyncAsync(Race race)
    {
        await using var db = NewContext();
        await NewService(db).SyncAsync(race, TestContext.Current.CancellationToken);
    }

    private async Task<Race> AddRaceAsync(string circuitId, DateTimeOffset? raceStart, bool isCancelled = false)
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
            IsCancelled = isCancelled,
            Sessions = [new Session { Type = SessionType.Qualifying, StartsAt = Utc(2026, 11, 21, 4, 0) }],
        };
        if (raceStart is not null)
        {
            race.Sessions.Add(new Session { Type = SessionType.Race, StartsAt = raceStart.Value });
        }

        await using var db = NewContext();
        db.Races.Add(race);
        await db.SaveChangesAsync(TestContext.Current.CancellationToken);
        return race;
    }

    private async Task AddDriverAsync(SeasonDriver driver, bool isActive)
    {
        await using var db = NewContext();
        db.Drivers.Add(new Driver
        {
            JolpicaId = driver.JolpicaId,
            PermanentNumber = driver.PermanentNumber,
            Code = driver.Code,
            GivenName = driver.GivenName,
            FamilyName = driver.FamilyName,
            Nationality = driver.Nationality,
            IsActive = isActive,
        });
        await db.SaveChangesAsync(TestContext.Current.CancellationToken);
    }

    private async Task<Race> ReadRaceAsync(int id)
    {
        await using var db = NewContext();
        return await db.Races.AsNoTracking()
            .Include(r => r.PoleDriver)
            .Include(r => r.Results).ThenInclude(r => r.Driver)
            .SingleAsync(r => r.Id == id, TestContext.Current.CancellationToken);
    }

    private async Task<Dictionary<string, Driver>> ReadDriversAsync()
    {
        await using var db = NewContext();
        return await db.Drivers.AsNoTracking().ToDictionaryAsync(d => d.JolpicaId, TestContext.Current.CancellationToken);
    }

    private async Task AssertRaceHoldsAsync(int raceId, PublishedResults expected)
    {
        var saved = await ReadRaceAsync(raceId);
        Assert.Equal(expected.PoleDriver.JolpicaId, saved.PoleDriver?.JolpicaId);
        Assert.Equal(
            expected.Drivers.Select(d => (d.Driver.JolpicaId, d.Position, d.PositionText, d.Status, d.FastestLapRank)),
            saved.Results.OrderBy(r => r.Position)
                .Select(r => (r.Driver!.JolpicaId, r.Position, r.PositionText, r.Status, r.FastestLapRank)));
    }

    private async Task AssertInactiveDriverAsync(SeasonDriver expected)
    {
        var drivers = await ReadDriversAsync();
        Assert.Equal(2, drivers.Count);
        Assert.Contains(expected.JolpicaId, drivers);
        var saved = drivers[expected.JolpicaId];
        Assert.Equal(
            expected,
            new SeasonDriver(saved.JolpicaId, saved.PermanentNumber, saved.Code, saved.GivenName, saved.FamilyName, saved.Nationality));
        Assert.False(saved.IsActive);
    }

    private async Task AssertNothingSavedAndStillDueAsync(Race race)
    {
        var saved = await ReadRaceAsync(race.Id);
        Assert.Null(saved.PoleDriverId);
        Assert.Empty(saved.Results);
        Assert.Empty(await ReadDriversAsync());
        Assert.Equal(race.Id, (await FindDueRaceAsync())?.Id);
    }

    private static DateTimeOffset Utc(int year, int month, int day, int hour, int minute) =>
        new(year, month, day, hour, minute, 0, TimeSpan.Zero);
}
