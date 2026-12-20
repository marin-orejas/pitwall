using Microsoft.Data.Sqlite;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Time.Testing;
using PitWall.Business.Predictions;
using PitWall.Data;
using PitWall.Data.Entities;
using PitWall.Data.Predictions;
using PitWall.Data.Races;

namespace PitWall.Tests.Business;

public sealed class PredictionServiceTests : IDisposable
{
    private const int UnknownId = 9999;

    private static readonly DateTimeOffset VegasQualifyingStart = new(2026, 11, 21, 4, 0, 0, TimeSpan.Zero);

    private readonly SqliteConnection connection = new("DataSource=:memory:");
    private readonly FakeTimeProvider clock = new(new DateTimeOffset(2026, 11, 1, 12, 0, 0, TimeSpan.Zero));
    private readonly User ana = NewUser("ana");
    private readonly User ivo = NewUser("ivo");
    private readonly Race australia = NewRace("albert_park", 1);
    private readonly Race china = NewRace("shanghai", 2);
    private readonly Race cancelledRace = NewRace("imola", 3, isCancelled: true);
    private readonly Race vegas = NewRace("vegas", 21);
    private readonly Driver verstappen = NewDriver("Max", "Verstappen");
    private readonly Driver ralfSchumacher = NewDriver("Ralf", "Schumacher");
    private readonly Driver michaelSchumacher = NewDriver("Michael", "Schumacher");
    private readonly Driver norris = NewDriver("Lando", "Norris");
    private readonly Driver albon = NewDriver("Alexander", "Albon");
    private readonly Driver inactiveHerta = NewDriver("Colton", "Herta", isActive: false);

    public PredictionServiceTests()
    {
        connection.Open();
        using var db = NewContext();
        db.Database.EnsureCreated();
        db.Users.AddRange(ana, ivo);
        vegas.Sessions.Add(new Session { Type = SessionType.Qualifying, StartsAt = VegasQualifyingStart });
        db.Races.AddRange(australia, china, cancelledRace, vegas);
        db.Drivers.AddRange(verstappen, ralfSchumacher, michaelSchumacher, norris, albon, inactiveHerta);
        db.SaveChanges();
    }

    private PredictionPicks ValidPicks =>
        new(verstappen.Id, norris.Id, albon.Id, ralfSchumacher.Id, michaelSchumacher.Id);

    private PredictionPicks OtherValidPicks =>
        new(albon.Id, michaelSchumacher.Id, verstappen.Id, norris.Id, ralfSchumacher.Id);

    public void Dispose() => connection.Dispose();

    [Fact]
    public async Task DriversAreActiveOnlyAndOrderedByFamilyNameThenGivenName()
    {
        await using var db = NewContext();

        var drivers = await NewService(db).GetDriversAsync(TestContext.Current.CancellationToken);

        Assert.Equal(
            [
                new DriverSummary(albon.Id, "Alexander", "Albon"),
                new DriverSummary(norris.Id, "Lando", "Norris"),
                new DriverSummary(michaelSchumacher.Id, "Michael", "Schumacher"),
                new DriverSummary(ralfSchumacher.Id, "Ralf", "Schumacher"),
                new DriverSummary(verstappen.Id, "Max", "Verstappen"),
            ],
            drivers);
    }

    [Fact]
    public async Task GetReturnsNullWhenUserHasNoPredictionForRace()
    {
        await StoreAsync(NewPrediction(ivo, australia, ValidPicks), NewPrediction(ana, china, ValidPicks));

        var picks = await GetAsync(ana, australia);

        Assert.Null(picks);
    }

    [Fact]
    public async Task GetReturnsStoredPicks()
    {
        await StoreAsync(NewPrediction(ana, australia, ValidPicks));

        var picks = await GetAsync(ana, australia);

        Assert.Equal(ValidPicks, picks);
    }

    [Fact]
    public async Task SaveStoresValidPicksForUserAndRace()
    {
        var result = await SaveAsync(ana, australia.Id, ValidPicks);

        AssertSaved(result);
        var stored = Assert.Single(await ReadPredictionsAsync());
        Assert.Equal((ana.Id, australia.Id), (stored.UserId, stored.RaceId));
        Assert.Equal(ValidPicks, PicksOf(stored));
    }

    [Fact]
    public async Task SavedPicksAreReturnedWhenReadAgain()
    {
        await SaveAsync(ana, australia.Id, ValidPicks);

        var picks = await GetAsync(ana, australia);

        Assert.Equal(ValidPicks, picks);
    }

    [Fact]
    public async Task SecondSaveReplacesFirstPrediction()
    {
        await SaveAsync(ana, australia.Id, ValidPicks);

        var result = await SaveAsync(ana, australia.Id, OtherValidPicks);

        AssertSaved(result);
        var stored = Assert.Single(await ReadPredictionsAsync());
        Assert.Equal(OtherValidPicks, PicksOf(stored));
    }

    [Fact]
    public async Task PredictionsOfTwoUsersForSameRaceAreIndependent()
    {
        await SaveAsync(ana, australia.Id, ValidPicks);

        await SaveAsync(ivo, australia.Id, OtherValidPicks);

        Assert.Equal(ValidPicks, await GetAsync(ana, australia));
        Assert.Equal(OtherValidPicks, await GetAsync(ivo, australia));
    }

    [Fact]
    public async Task PredictionsOfOneUserForTwoRacesAreIndependent()
    {
        await SaveAsync(ana, australia.Id, ValidPicks);

        await SaveAsync(ana, china.Id, OtherValidPicks);

        Assert.Equal(ValidPicks, await GetAsync(ana, australia));
        Assert.Equal(OtherValidPicks, await GetAsync(ana, china));
    }

    [Fact]
    public async Task PoleAndFastestLapMayRepeatPodiumDriver()
    {
        var picks = ValidPicks with { PoleDriverId = norris.Id, FastestLapDriverId = norris.Id };

        var result = await SaveAsync(ana, australia.Id, picks);

        AssertSaved(result);
        Assert.Equal(picks, PicksOf(Assert.Single(await ReadPredictionsAsync())));
    }

    [Theory]
    [InlineData("norris", "norris", "albon", nameof(PredictionPicks.SecondDriverId))]
    [InlineData("norris", "albon", "norris", nameof(PredictionPicks.ThirdDriverId))]
    [InlineData("albon", "norris", "norris", nameof(PredictionPicks.ThirdDriverId))]
    [InlineData("norris", "norris", "norris", nameof(PredictionPicks.SecondDriverId), nameof(PredictionPicks.ThirdDriverId))]
    public async Task RejectsSameDriverOnTwoPodiumPlaces(string first, string second, string third, params string[] expectedFields)
    {
        var result = await SaveAsync(ana, australia.Id, WithPodium(first, second, third));

        AssertInvalid(result, expectedFields);
        Assert.Empty(await ReadPredictionsAsync());
    }

    [Fact]
    public async Task RejectedPicksLeaveExistingPredictionUnchanged()
    {
        await StoreAsync(NewPrediction(ana, australia, ValidPicks));

        var result = await SaveAsync(ana, australia.Id, OtherValidPicks with { SecondDriverId = OtherValidPicks.FirstDriverId });

        AssertInvalid(result, nameof(PredictionPicks.SecondDriverId));
        Assert.Equal(ValidPicks, PicksOf(Assert.Single(await ReadPredictionsAsync())));
    }

    [Theory]
    [InlineData(nameof(PredictionPicks.PoleDriverId))]
    [InlineData(nameof(PredictionPicks.FirstDriverId))]
    [InlineData(nameof(PredictionPicks.SecondDriverId))]
    [InlineData(nameof(PredictionPicks.ThirdDriverId))]
    [InlineData(nameof(PredictionPicks.FastestLapDriverId))]
    public async Task RejectsUnknownDriverOnItsField(string field)
    {
        var result = await SaveAsync(ana, australia.Id, WithDriver(field, UnknownId));

        AssertInvalid(result, field);
        Assert.Empty(await ReadPredictionsAsync());
    }

    [Theory]
    [InlineData(nameof(PredictionPicks.PoleDriverId))]
    [InlineData(nameof(PredictionPicks.FirstDriverId))]
    [InlineData(nameof(PredictionPicks.SecondDriverId))]
    [InlineData(nameof(PredictionPicks.ThirdDriverId))]
    [InlineData(nameof(PredictionPicks.FastestLapDriverId))]
    public async Task RejectsInactiveDriverOnItsField(string field)
    {
        var result = await SaveAsync(ana, australia.Id, WithDriver(field, inactiveHerta.Id));

        AssertInvalid(result, field);
        Assert.Empty(await ReadPredictionsAsync());
    }

    [Fact]
    public async Task ReportsEveryFieldWithUnavailableDriver()
    {
        var picks = ValidPicks with { PoleDriverId = UnknownId, FastestLapDriverId = inactiveHerta.Id };

        var result = await SaveAsync(ana, australia.Id, picks);

        AssertInvalid(result, nameof(PredictionPicks.PoleDriverId), nameof(PredictionPicks.FastestLapDriverId));
    }

    [Fact]
    public async Task ReturnsRaceNotFoundForUnknownRace()
    {
        var result = await SaveAsync(ana, UnknownId, ValidPicks);

        Assert.Equal(SavePredictionStatus.RaceNotFound, result.Status);
        Assert.Empty(await ReadPredictionsAsync());
    }

    [Fact]
    public async Task ReturnsRaceNotFoundForCancelledRace()
    {
        var result = await SaveAsync(ana, cancelledRace.Id, ValidPicks);

        Assert.Equal(SavePredictionStatus.RaceNotFound, result.Status);
        Assert.Empty(await ReadPredictionsAsync());
    }

    [Fact]
    public async Task LockedRaceRejectsNewPrediction()
    {
        clock.SetUtcNow(VegasQualifyingStart);

        var result = await SaveAsync(ana, vegas.Id, ValidPicks);

        AssertLocked(result);
        Assert.Empty(await ReadPredictionsAsync());
    }

    [Fact]
    public async Task LockedRaceKeepsExistingPredictionReadable()
    {
        await StoreAsync(NewPrediction(ana, vegas, ValidPicks));
        clock.SetUtcNow(VegasQualifyingStart);

        var result = await SaveAsync(ana, vegas.Id, OtherValidPicks);

        AssertLocked(result);
        Assert.Equal(ValidPicks, await GetAsync(ana, vegas));
    }

    [Fact]
    public async Task LockedRaceRejectsInvalidPicksAsLocked()
    {
        clock.SetUtcNow(VegasQualifyingStart);

        var result = await SaveAsync(ana, vegas.Id, ValidPicks with { PoleDriverId = UnknownId });

        AssertLocked(result);
    }

    private static void AssertLocked(SavePredictionResult result)
    {
        Assert.Equal(SavePredictionStatus.Locked, result.Status);
        Assert.Empty(result.Errors);
    }

    private static void AssertSaved(SavePredictionResult result)
    {
        Assert.Equal(SavePredictionStatus.Saved, result.Status);
        Assert.Empty(result.Errors);
    }

    private static void AssertInvalid(SavePredictionResult result, params string[] expectedFields)
    {
        Assert.Equal(SavePredictionStatus.Invalid, result.Status);
        Assert.Equal(
            expectedFields.Order(StringComparer.Ordinal),
            result.Errors.Select(e => e.Field).Order(StringComparer.Ordinal));
    }

    private PitWallDbContext NewContext() =>
        new(new DbContextOptionsBuilder<PitWallDbContext>().UseSqlite(connection).Options);

    private PredictionService NewService(PitWallDbContext db) =>
        new(new PredictionRepository(db), new DriverRepository(db), new RaceRepository(db), new LockPolicy(clock));

    private async Task<SavePredictionResult> SaveAsync(User user, int raceId, PredictionPicks picks)
    {
        await using var db = NewContext();
        return await NewService(db).SaveAsync(user.Id, raceId, picks, TestContext.Current.CancellationToken);
    }

    private async Task<PredictionPicks?> GetAsync(User user, Race race)
    {
        await using var db = NewContext();
        return await NewService(db).GetAsync(user.Id, race.Id, TestContext.Current.CancellationToken);
    }

    private async Task StoreAsync(params Prediction[] predictions)
    {
        await using var db = NewContext();
        db.Predictions.AddRange(predictions);
        await db.SaveChangesAsync(TestContext.Current.CancellationToken);
    }

    private async Task<List<Prediction>> ReadPredictionsAsync()
    {
        await using var db = NewContext();
        return await db.Predictions.AsNoTracking().ToListAsync(TestContext.Current.CancellationToken);
    }

    private PredictionPicks WithPodium(string first, string second, string third) =>
        ValidPicks with
        {
            FirstDriverId = ActiveDriver(first).Id,
            SecondDriverId = ActiveDriver(second).Id,
            ThirdDriverId = ActiveDriver(third).Id,
        };

    private Driver ActiveDriver(string name) => name switch
    {
        "norris" => norris,
        "albon" => albon,
        _ => throw new ArgumentOutOfRangeException(nameof(name)),
    };

    private PredictionPicks WithDriver(string field, int driverId) => field switch
    {
        nameof(PredictionPicks.PoleDriverId) => ValidPicks with { PoleDriverId = driverId },
        nameof(PredictionPicks.FirstDriverId) => ValidPicks with { FirstDriverId = driverId },
        nameof(PredictionPicks.SecondDriverId) => ValidPicks with { SecondDriverId = driverId },
        nameof(PredictionPicks.ThirdDriverId) => ValidPicks with { ThirdDriverId = driverId },
        nameof(PredictionPicks.FastestLapDriverId) => ValidPicks with { FastestLapDriverId = driverId },
        _ => throw new ArgumentOutOfRangeException(nameof(field)),
    };

    private static PredictionPicks PicksOf(Prediction prediction) =>
        new(
            prediction.PoleDriverId,
            prediction.FirstDriverId,
            prediction.SecondDriverId,
            prediction.ThirdDriverId,
            prediction.FastestLapDriverId);

    private static Prediction NewPrediction(User user, Race race, PredictionPicks picks) =>
        new()
        {
            UserId = user.Id,
            RaceId = race.Id,
            PoleDriverId = picks.PoleDriverId,
            FirstDriverId = picks.FirstDriverId,
            SecondDriverId = picks.SecondDriverId,
            ThirdDriverId = picks.ThirdDriverId,
            FastestLapDriverId = picks.FastestLapDriverId,
        };

    private static User NewUser(string uid) =>
        new() { FirebaseUid = uid, CreatedAt = new DateTimeOffset(2026, 3, 1, 12, 0, 0, TimeSpan.Zero) };

    private static Race NewRace(string circuitId, int round, bool isCancelled = false) =>
        new()
        {
            Season = 2026,
            CircuitId = circuitId,
            Round = round,
            Name = $"{circuitId} GP",
            CircuitName = $"{circuitId} circuit",
            Locality = $"{circuitId} city",
            Country = $"{circuitId} country",
            IsCancelled = isCancelled,
        };

    private static Driver NewDriver(string givenName, string familyName, bool isActive = true) =>
        new()
        {
            JolpicaId = $"{givenName}_{familyName}",
            GivenName = givenName,
            FamilyName = familyName,
            Nationality = "Test",
            IsActive = isActive,
        };
}
