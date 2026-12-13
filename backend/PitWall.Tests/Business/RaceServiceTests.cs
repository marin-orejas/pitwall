using Microsoft.Data.Sqlite;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Time.Testing;
using PitWall.Business.Races;
using PitWall.Data;
using PitWall.Data.Entities;
using PitWall.Data.Races;

namespace PitWall.Tests.Business;

public sealed class RaceServiceTests : IDisposable
{
    private static readonly DateTimeOffset VegasRaceStart = Utc(2026, 11, 22, 4, 0);

    private readonly SqliteConnection connection = new("DataSource=:memory:");
    private readonly FakeTimeProvider clock = new(Utc(2026, 11, 1, 12, 0));
    private readonly PitWallDbContext serviceDb;

    public RaceServiceTests()
    {
        connection.Open();
        serviceDb = NewContext();
        serviceDb.Database.EnsureCreated();
    }

    public void Dispose()
    {
        serviceDb.Dispose();
        connection.Dispose();
    }

    [Fact]
    public async Task CalendarReturnsRacesOfLatestSeasonInRoundOrder()
    {
        await SeedAsync(
            NewRace(2025, "yas_marina", 24, (SessionType.Race, Utc(2025, 12, 7, 13, 0))),
            NewRace(2026, "vegas", 21, (SessionType.Race, VegasRaceStart)),
            NewRace(2026, "albert_park", 1, (SessionType.Race, Utc(2026, 3, 8, 4, 0))),
            NewRace(2026, "shanghai", 2, (SessionType.Race, Utc(2026, 3, 15, 7, 0))));

        var calendar = await NewService().GetCalendarAsync(TestContext.Current.CancellationToken);

        Assert.Equal([1, 2, 21], calendar.Select(r => r.Round));
        Assert.All(calendar, r => Assert.Equal(2026, r.Season));
    }

    [Fact]
    public async Task CalendarOmitsCancelledRace()
    {
        await SeedAsync(
            NewRace(2026, "albert_park", 1, (SessionType.Race, Utc(2026, 3, 8, 4, 0))),
            Cancelled(NewRace(2026, "shanghai", 2, (SessionType.Race, Utc(2026, 3, 15, 7, 0)))));

        var calendar = await NewService().GetCalendarAsync(TestContext.Current.CancellationToken);

        Assert.Equal("albert_park GP", Assert.Single(calendar).Name);
    }

    [Fact]
    public async Task CalendarIgnoresSeasonWithOnlyCancelledRaces()
    {
        await SeedAsync(
            NewRace(2026, "albert_park", 1, (SessionType.Race, Utc(2026, 3, 8, 4, 0))),
            Cancelled(NewRace(2027, "albert_park", 1, (SessionType.Race, Utc(2027, 3, 7, 4, 0)))));

        var calendar = await NewService().GetCalendarAsync(TestContext.Current.CancellationToken);

        Assert.Equal(2026, Assert.Single(calendar).Season);
    }

    [Fact]
    public async Task CalendarIsEmptyForEmptyDatabase()
    {
        var calendar = await NewService().GetCalendarAsync(TestContext.Current.CancellationToken);

        Assert.Empty(calendar);
    }

    [Fact]
    public async Task CalendarTakesRaceStartFromRaceSessionInUtc()
    {
        await SeedAsync(NewRace(2026, "vegas", 21,
            (SessionType.Qualifying, Utc(2026, 11, 21, 4, 0)),
            (SessionType.Race, VegasRaceStart.ToOffset(TimeSpan.FromHours(-8)))));

        var calendar = await NewService().GetCalendarAsync(TestContext.Current.CancellationToken);

        var race = Assert.Single(calendar);
        Assert.Equal(VegasRaceStart, race.RaceStartsAt);
        Assert.Equal(TimeSpan.Zero, race.RaceStartsAt!.Value.Offset);
    }

    [Theory]
    [InlineData(0, RaceStatus.Completed)]
    [InlineData(-1, RaceStatus.Upcoming)]
    public async Task CalendarMarksRaceCompletedFromRaceStart(int minutesFromRaceStart, RaceStatus expected)
    {
        await SeedAsync(NewRace(2026, "vegas", 21, (SessionType.Race, VegasRaceStart)));
        clock.SetUtcNow(VegasRaceStart.AddMinutes(minutesFromRaceStart));

        var calendar = await NewService().GetCalendarAsync(TestContext.Current.CancellationToken);

        Assert.Equal(expected, Assert.Single(calendar).Status);
    }

    [Fact]
    public async Task CalendarShowsRaceWithoutRaceSessionAsUpcomingWithoutStart()
    {
        await SeedAsync(NewRace(2026, "vegas", 21, (SessionType.Qualifying, Utc(2026, 11, 21, 4, 0))));
        clock.SetUtcNow(Utc(2026, 12, 31, 0, 0));

        var calendar = await NewService().GetCalendarAsync(TestContext.Current.CancellationToken);

        var race = Assert.Single(calendar);
        Assert.Null(race.RaceStartsAt);
        Assert.Equal(RaceStatus.Upcoming, race.Status);
    }

    [Fact]
    public async Task WeekendReturnsAllFiveSprintSessionsInStartOrder()
    {
        var china = NewRace(2026, "shanghai", 2,
            (SessionType.Race, Utc(2026, 3, 15, 7, 0)),
            (SessionType.Qualifying, Utc(2026, 3, 14, 7, 0)),
            (SessionType.FirstPractice, Utc(2026, 3, 13, 3, 30)),
            (SessionType.Sprint, Utc(2026, 3, 14, 3, 0)),
            (SessionType.SprintQualifying, Utc(2026, 3, 13, 7, 30)));
        await SeedAsync(china);

        var weekend = await NewService().GetWeekendAsync(china.Id, TestContext.Current.CancellationToken);

        Assert.NotNull(weekend);
        Assert.Equal(
            [
                new RaceSession(SessionType.FirstPractice, Utc(2026, 3, 13, 3, 30)),
                new RaceSession(SessionType.SprintQualifying, Utc(2026, 3, 13, 7, 30)),
                new RaceSession(SessionType.Sprint, Utc(2026, 3, 14, 3, 0)),
                new RaceSession(SessionType.Qualifying, Utc(2026, 3, 14, 7, 0)),
                new RaceSession(SessionType.Race, Utc(2026, 3, 15, 7, 0)),
            ],
            weekend.Sessions);
        Assert.Equal(
            (china.Id, 2026, 2, "shanghai GP", "shanghai circuit", "shanghai city", "shanghai country"),
            (weekend.Id, weekend.Season, weekend.Round, weekend.Name, weekend.CircuitName, weekend.Locality, weekend.Country));
    }

    [Fact]
    public async Task WeekendReturnsSessionTimesInUtc()
    {
        var pacific = TimeSpan.FromHours(-8);
        var vegas = NewRace(2026, "vegas", 21,
            (SessionType.Qualifying, Utc(2026, 11, 21, 4, 0).ToOffset(pacific)),
            (SessionType.Race, VegasRaceStart.ToOffset(pacific)));
        await SeedAsync(vegas);

        var weekend = await NewService().GetWeekendAsync(vegas.Id, TestContext.Current.CancellationToken);

        Assert.NotNull(weekend);
        Assert.Equal([Utc(2026, 11, 21, 4, 0), VegasRaceStart], weekend.Sessions.Select(s => s.StartsAt));
        Assert.All(weekend.Sessions, s => Assert.Equal(TimeSpan.Zero, s.StartsAt.Offset));
    }

    [Theory]
    [InlineData(0, RaceStatus.Completed)]
    [InlineData(-1, RaceStatus.Upcoming)]
    public async Task WeekendIsCompletedFromRaceStart(int minutesFromRaceStart, RaceStatus expected)
    {
        var vegas = NewRace(2026, "vegas", 21, (SessionType.Race, VegasRaceStart));
        await SeedAsync(vegas);
        clock.SetUtcNow(VegasRaceStart.AddMinutes(minutesFromRaceStart));

        var weekend = await NewService().GetWeekendAsync(vegas.Id, TestContext.Current.CancellationToken);

        Assert.Equal(expected, weekend?.Status);
    }

    [Fact]
    public async Task WeekendIsNullForUnknownRace()
    {
        var vegas = NewRace(2026, "vegas", 21, (SessionType.Race, VegasRaceStart));
        await SeedAsync(vegas);

        var weekend = await NewService().GetWeekendAsync(vegas.Id + 1, TestContext.Current.CancellationToken);

        Assert.Null(weekend);
    }

    [Fact]
    public async Task WeekendIsNullForCancelledRace()
    {
        var vegas = Cancelled(NewRace(2026, "vegas", 21, (SessionType.Race, VegasRaceStart)));
        await SeedAsync(vegas);

        var weekend = await NewService().GetWeekendAsync(vegas.Id, TestContext.Current.CancellationToken);

        Assert.Null(weekend);
    }

    private PitWallDbContext NewContext() =>
        new(new DbContextOptionsBuilder<PitWallDbContext>().UseSqlite(connection).Options);

    private RaceService NewService() => new(new RaceRepository(serviceDb), clock);

    private async Task SeedAsync(params Race[] races)
    {
        await using var db = NewContext();
        db.Races.AddRange(races);
        await db.SaveChangesAsync(TestContext.Current.CancellationToken);
    }

    private static Race NewRace(int season, string circuitId, int round, params (SessionType Type, DateTimeOffset StartsAt)[] sessions) =>
        new()
        {
            Season = season,
            CircuitId = circuitId,
            Round = round,
            Name = $"{circuitId} GP",
            CircuitName = $"{circuitId} circuit",
            Locality = $"{circuitId} city",
            Country = $"{circuitId} country",
            Sessions = [.. sessions.Select(s => new Session { Type = s.Type, StartsAt = s.StartsAt })],
        };

    private static Race Cancelled(Race race)
    {
        race.IsCancelled = true;
        return race;
    }

    private static DateTimeOffset Utc(int year, int month, int day, int hour, int minute) =>
        new(year, month, day, hour, minute, 0, TimeSpan.Zero);
}
