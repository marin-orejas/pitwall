using Microsoft.Data.Sqlite;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Logging.Abstractions;
using Microsoft.Extensions.Time.Testing;
using PitWall.Business.Predictions;
using PitWall.Business.Races;
using PitWall.Data;
using PitWall.Data.Entities;
using PitWall.Data.Races;

namespace PitWall.Tests.Business;

public sealed class CalendarSyncServiceTests : IDisposable
{
    private static readonly ScheduledRace Australia = new(
        2026, "albert_park", 1, "Australian Grand Prix", "Albert Park Grand Prix Circuit", "Melbourne", "Australia",
        [
            new ScheduledSession(SessionType.FirstPractice, Utc(2026, 3, 6, 1, 30)),
            new ScheduledSession(SessionType.SecondPractice, Utc(2026, 3, 6, 5, 0)),
            new ScheduledSession(SessionType.ThirdPractice, Utc(2026, 3, 7, 1, 30)),
            new ScheduledSession(SessionType.Qualifying, Utc(2026, 3, 7, 5, 0)),
            new ScheduledSession(SessionType.Race, Utc(2026, 3, 8, 4, 0)),
        ]);

    private static readonly ScheduledRace China = new(
        2026, "shanghai", 2, "Chinese Grand Prix", "Shanghai International Circuit", "Shanghai", "China",
        [
            new ScheduledSession(SessionType.FirstPractice, Utc(2026, 3, 13, 3, 30)),
            new ScheduledSession(SessionType.SprintQualifying, Utc(2026, 3, 13, 7, 30)),
            new ScheduledSession(SessionType.Sprint, Utc(2026, 3, 14, 3, 0)),
            new ScheduledSession(SessionType.Qualifying, Utc(2026, 3, 14, 7, 0)),
            new ScheduledSession(SessionType.Race, Utc(2026, 3, 15, 7, 0)),
        ]);

    private static readonly ScheduledRace LasVegas = new(
        2026, "vegas", 21, "Las Vegas Grand Prix", "Las Vegas Strip Street Circuit", "Las Vegas", "USA",
        [
            new ScheduledSession(SessionType.FirstPractice, Utc(2026, 11, 20, 0, 30)),
            new ScheduledSession(SessionType.SecondPractice, Utc(2026, 11, 20, 4, 0)),
            new ScheduledSession(SessionType.ThirdPractice, Utc(2026, 11, 21, 0, 30)),
            new ScheduledSession(SessionType.Qualifying, Utc(2026, 11, 21, 4, 0)),
            new ScheduledSession(SessionType.Race, Utc(2026, 11, 22, 4, 0)),
        ]);

    private static readonly SeasonDriver Albon = new("albon", 23, "ALB", "Alexander", "Albon", "Thai");
    private static readonly SeasonDriver Herta = new("colton_herta", null, "HER", "Colton", "Herta", "American");
    private static readonly SeasonDriver Norris = new("norris", 1, "NOR", "Lando", "Norris", "British");
    private static readonly SeasonDriver Verstappen = new("max_verstappen", 3, "VER", "Max", "Verstappen", "Dutch");

    private readonly SqliteConnection connection = new("DataSource=:memory:");
    private readonly FakeRaceDataProvider provider = new();
    private readonly FakeTimeProvider clock = new(Utc(2026, 3, 1, 12, 0));

    public CalendarSyncServiceTests()
    {
        connection.Open();
        using var db = NewContext();
        db.Database.EnsureCreated();
    }

    public void Dispose() => connection.Dispose();

    [Fact]
    public async Task FirstSyncSavesEveryRaceWithItsSessionsAndEveryDriver()
    {
        provider.Races = [Australia, China, LasVegas];
        provider.Drivers = [Albon, Herta, Norris, Verstappen];

        await SyncAsync();

        await AssertDatabaseHoldsAsync([Australia, China, LasVegas], [Albon, Herta, Norris, Verstappen]);
    }

    [Fact]
    public async Task SavesSprintWeekendWithAllFiveSessionsAndMainQualifying()
    {
        provider.Races = [China];

        await SyncAsync();

        var race = Assert.Single(await ReadRacesAsync());
        Assert.Equal(
            [SessionType.FirstPractice, SessionType.SprintQualifying, SessionType.Sprint, SessionType.Qualifying, SessionType.Race],
            race.Sessions.OrderBy(s => s.StartsAt).Select(s => s.Type));
        var mainQualifying = Assert.Single(race.Sessions, s => s.Type == SessionType.Qualifying);
        var sprintQualifying = Assert.Single(race.Sessions, s => s.Type == SessionType.SprintQualifying);
        Assert.Equal(Utc(2026, 3, 14, 7, 0), mainQualifying.StartsAt);
        Assert.Equal(Utc(2026, 3, 13, 7, 30), sprintQualifying.StartsAt);
        Assert.NotEqual(sprintQualifying.Id, mainQualifying.Id);
    }

    [Fact]
    public async Task SecondSyncWithSameDataCreatesNoDuplicates()
    {
        provider.Races = [Australia, China, LasVegas];
        provider.Drivers = [Albon, Herta, Norris, Verstappen];
        await SyncAsync();

        await SyncAsync();

        await using var db = NewContext();
        Assert.Equal(3, await db.Races.CountAsync(TestContext.Current.CancellationToken));
        Assert.Equal(15, await db.Sessions.CountAsync(TestContext.Current.CancellationToken));
        Assert.Equal(4, await db.Drivers.CountAsync(TestContext.Current.CancellationToken));
    }

    [Fact]
    public async Task SecondSyncUpdatesChangedRecordsInPlace()
    {
        provider.Races = [Australia, LasVegas];
        provider.Drivers = [Albon, Herta];
        await SyncAsync();
        var before = await ReadRacesAsync();
        var driversBefore = await ReadDriversAsync();
        provider.Races =
        [
            Australia with { Name = "Australian Grand Prix 2026" },
            WithSessionAt(LasVegas, SessionType.Race, Utc(2026, 11, 22, 6, 0)),
        ];
        provider.Drivers = [Albon, Herta with { PermanentNumber = 26 }];

        await SyncAsync();

        var after = await ReadRacesAsync();
        var driversAfter = await ReadDriversAsync();
        Assert.Equal(before.Single(r => r.Round == 1).Id, after.Single(r => r.Round == 1).Id);
        Assert.Equal("Australian Grand Prix 2026", after.Single(r => r.Round == 1).Name);
        var raceBefore = before.Single(r => r.Round == 21).Sessions.Single(s => s.Type == SessionType.Race);
        var raceAfter = after.Single(r => r.Round == 21).Sessions.Single(s => s.Type == SessionType.Race);
        Assert.Equal(raceBefore.Id, raceAfter.Id);
        Assert.Equal(Utc(2026, 11, 22, 6, 0), raceAfter.StartsAt);
        Assert.Equal(driversBefore.Single(d => d.JolpicaId == "colton_herta").Id, driversAfter.Single(d => d.JolpicaId == "colton_herta").Id);
        Assert.Equal(26, driversAfter.Single(d => d.JolpicaId == "colton_herta").PermanentNumber);
    }

    [Fact]
    public async Task RemovesSessionMissingFromSourceAndAddsNewSession()
    {
        provider.Races = [WithoutSession(Australia, SessionType.Qualifying)];
        await SyncAsync();
        provider.Races = [WithoutSession(Australia, SessionType.ThirdPractice)];

        await SyncAsync();

        var race = Assert.Single(await ReadRacesAsync());
        Assert.Equal(
            [SessionType.FirstPractice, SessionType.SecondPractice, SessionType.Qualifying, SessionType.Race],
            race.Sessions.OrderBy(s => s.StartsAt).Select(s => s.Type));
        Assert.Equal(Utc(2026, 3, 7, 5, 0), race.Sessions.Single(s => s.Type == SessionType.Qualifying).StartsAt);
        await using var db = NewContext();
        Assert.Equal(4, await db.Sessions.CountAsync(TestContext.Current.CancellationToken));
    }

    [Fact]
    public async Task PredictionStaysLockedWhenStartedQualifyingIsMissingFromSource()
    {
        provider.Races = [LasVegas];
        await SyncAsync();
        clock.SetUtcNow(Utc(2026, 11, 21, 5, 0));
        provider.Races = [WithoutSession(LasVegas, SessionType.Qualifying)];

        await SyncAsync();

        Assert.True(new LockPolicy(clock).IsLocked(Assert.Single(await ReadRacesAsync())));
    }

    [Fact]
    public async Task KeepsRaceAndDriverMissingFromSource()
    {
        provider.Races = [Australia, China];
        provider.Drivers = [Albon, Herta];
        await SyncAsync();
        provider.Races = [Australia];
        provider.Drivers = [Albon];

        await SyncAsync();

        await AssertDatabaseHoldsAsync([Australia, China], [Albon, Herta]);
    }

    [Fact]
    public async Task MarksDriversInResponseActive()
    {
        provider.Drivers = [Albon, Norris];

        await SyncAsync();

        Assert.Equal([("albon", true), ("norris", true)], await ReadDriverFlagsAsync());
    }

    [Fact]
    public async Task MarksDriverMissingFromResponseInactiveWithoutDeletingIt()
    {
        provider.Drivers = [Albon, Herta];
        await SyncAsync();
        provider.Drivers = [Albon];

        await SyncAsync();

        Assert.Equal([("albon", true), ("colton_herta", false)], await ReadDriverFlagsAsync());
    }

    [Fact]
    public async Task MarksReturningDriverActiveAgain()
    {
        provider.Drivers = [Albon, Herta];
        await SyncAsync();
        await MarkInactiveAsync("colton_herta");

        await SyncAsync();

        Assert.Equal([("albon", true), ("colton_herta", true)], await ReadDriverFlagsAsync());
    }

    [Fact]
    public async Task KeepsDriverFlagsWhenSourceReturnsNoDrivers()
    {
        provider.Drivers = [Albon, Herta];
        await SyncAsync();
        await MarkInactiveAsync("colton_herta");
        provider.Drivers = [];

        await SyncAsync();

        Assert.Equal([("albon", true), ("colton_herta", false)], await ReadDriverFlagsAsync());
    }

    [Fact]
    public async Task MarksRaceMissingFromSourceAsCancelled()
    {
        provider.Races = [Australia, China];
        await SyncAsync();
        provider.Races = [Australia];

        await SyncAsync();

        var races = await ReadRacesAsync();
        Assert.Equal(2, races.Count);
        Assert.False(races.Single(r => r.CircuitId == "albert_park").IsCancelled);
        Assert.True(races.Single(r => r.CircuitId == "shanghai").IsCancelled);
    }

    [Fact]
    public async Task RestoresCancelledRaceWhenItReturns()
    {
        provider.Races = [Australia, China];
        await SyncAsync();
        await MarkCancelledAsync("shanghai");

        await SyncAsync();

        var races = await ReadRacesAsync();
        Assert.All(races, r => Assert.False(r.IsCancelled));
    }

    [Fact]
    public async Task DoesNotCancelRacesOfSeasonMissingFromResponse()
    {
        provider.Races = [Australia with { Season = 2025 }, Australia, China];
        await SyncAsync();
        provider.Races = [Australia];

        await SyncAsync();

        var races = await ReadRacesAsync();
        Assert.False(races.Single(r => r.Season == 2025).IsCancelled);
        Assert.False(races.Single(r => r.Season == 2026 && r.CircuitId == "albert_park").IsCancelled);
        Assert.True(races.Single(r => r.CircuitId == "shanghai").IsCancelled);
    }

    [Fact]
    public async Task KeepsAllRacesWhenSourceReturnsNoRaces()
    {
        provider.Races = [Australia, China];
        await SyncAsync();
        provider.Races = [Australia];
        await SyncAsync();
        provider.Races = [];

        await SyncAsync();

        var races = await ReadRacesAsync();
        Assert.Equal(2, races.Count);
        Assert.False(races.Single(r => r.CircuitId == "albert_park").IsCancelled);
        Assert.True(races.Single(r => r.CircuitId == "shanghai").IsCancelled);
    }

    [Fact]
    public async Task RenumberedRoundUpdatesSameRaceWithoutDuplicate()
    {
        provider.Races = [Australia, China, LasVegas];
        await SyncAsync();
        var before = await ReadRacesAsync();
        provider.Races = [Australia, LasVegas with { Round = 2 }];

        await SyncAsync();

        var after = await ReadRacesAsync();
        Assert.Equal(3, after.Count);
        var vegasBefore = before.Single(r => r.CircuitId == "vegas");
        var vegasAfter = after.Single(r => r.CircuitId == "vegas");
        Assert.Equal(vegasBefore.Id, vegasAfter.Id);
        Assert.Equal(2, vegasAfter.Round);
        Assert.Equal("Las Vegas Grand Prix", vegasAfter.Name);
        Assert.Equal("Chinese Grand Prix", after.Single(r => r.CircuitId == "shanghai").Name);
    }

    [Fact]
    public async Task ThrowsAndKeepsPreviousDataWhenRacesCallFails()
    {
        provider.Races = [Australia];
        provider.Drivers = [Albon];
        await SyncAsync();
        provider.Races = [Australia with { Name = "Australian Grand Prix 2026" }, China];
        provider.Drivers = [Albon with { PermanentNumber = 99 }, Herta];
        provider.RacesError = new HttpRequestException("Jolpica returned 503");

        await Assert.ThrowsAsync<HttpRequestException>(SyncAsync);

        await AssertDatabaseHoldsAsync([Australia], [Albon]);
    }

    [Fact]
    public async Task SavesNothingWhenDriversCallFailsAfterRacesSucceeded()
    {
        provider.Races = [Australia];
        provider.Drivers = [Albon];
        await SyncAsync();
        provider.Races =
        [
            WithSessionAt(Australia with { Name = "Australian Grand Prix 2026" }, SessionType.Qualifying, Utc(2026, 3, 7, 6, 0)),
            China,
        ];
        provider.Drivers = [Albon, Herta];
        provider.DriversError = new HttpRequestException("Jolpica returned 429");

        await Assert.ThrowsAsync<HttpRequestException>(SyncAsync);

        await AssertDatabaseHoldsAsync([Australia], [Albon]);
    }

    private PitWallDbContext NewContext() =>
        new(new DbContextOptionsBuilder<PitWallDbContext>().UseSqlite(connection).Options);

    private async Task SyncAsync()
    {
        await using var db = NewContext();
        var service = new CalendarSyncService(
            provider, new CalendarRepository(db, clock), NullLogger<CalendarSyncService>.Instance);
        await service.SyncAsync(TestContext.Current.CancellationToken);
    }

    private async Task<List<Race>> ReadRacesAsync()
    {
        await using var db = NewContext();
        return await db.Races.AsNoTracking().Include(r => r.Sessions).OrderBy(r => r.Round)
            .ToListAsync(TestContext.Current.CancellationToken);
    }

    private async Task MarkCancelledAsync(string circuitId)
    {
        await using var db = NewContext();
        var race = await db.Races.SingleAsync(r => r.CircuitId == circuitId, TestContext.Current.CancellationToken);
        race.IsCancelled = true;
        await db.SaveChangesAsync(TestContext.Current.CancellationToken);
    }

    private async Task MarkInactiveAsync(string jolpicaId)
    {
        await using var db = NewContext();
        var driver = await db.Drivers.SingleAsync(d => d.JolpicaId == jolpicaId, TestContext.Current.CancellationToken);
        driver.IsActive = false;
        await db.SaveChangesAsync(TestContext.Current.CancellationToken);
    }

    private async Task<IEnumerable<(string JolpicaId, bool IsActive)>> ReadDriverFlagsAsync() =>
        (await ReadDriversAsync()).Select(d => (d.JolpicaId, d.IsActive));

    private async Task<List<Driver>> ReadDriversAsync()
    {
        await using var db = NewContext();
        return await db.Drivers.AsNoTracking().OrderBy(d => d.JolpicaId)
            .ToListAsync(TestContext.Current.CancellationToken);
    }

    private async Task AssertDatabaseHoldsAsync(IReadOnlyList<ScheduledRace> races, IReadOnlyList<SeasonDriver> drivers)
    {
        var savedRaces = await ReadRacesAsync();
        Assert.Equal(
            races.OrderBy(r => r.Round).Select(r => (r.Season, r.CircuitId, r.Round, r.Name, r.CircuitName, r.Locality, r.Country)),
            savedRaces.Select(r => (r.Season, r.CircuitId, r.Round, r.Name, r.CircuitName, r.Locality, r.Country)));
        foreach (var expected in races)
        {
            var saved = savedRaces.Single(r => r.Season == expected.Season && r.CircuitId == expected.CircuitId);
            Assert.Equal(
                expected.Sessions.OrderBy(s => s.Type),
                saved.Sessions.Select(s => new ScheduledSession(s.Type, s.StartsAt)).OrderBy(s => s.Type));
            Assert.All(saved.Sessions, s => Assert.Equal(TimeSpan.Zero, s.StartsAt.Offset));
        }

        var savedDrivers = await ReadDriversAsync();
        Assert.Equal(
            drivers.OrderBy(d => d.JolpicaId, StringComparer.Ordinal),
            savedDrivers.Select(d => new SeasonDriver(d.JolpicaId, d.PermanentNumber, d.Code, d.GivenName, d.FamilyName, d.Nationality)));
    }

    private static ScheduledRace WithSessionAt(ScheduledRace race, SessionType type, DateTimeOffset startsAt) =>
        race with { Sessions = [.. race.Sessions.Select(s => s.Type == type ? s with { StartsAt = startsAt } : s)] };

    private static ScheduledRace WithoutSession(ScheduledRace race, SessionType type) =>
        race with { Sessions = [.. race.Sessions.Where(s => s.Type != type)] };

    private static DateTimeOffset Utc(int year, int month, int day, int hour, int minute) =>
        new(year, month, day, hour, minute, 0, TimeSpan.Zero);
}
