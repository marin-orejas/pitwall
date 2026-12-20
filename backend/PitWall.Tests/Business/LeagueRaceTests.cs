using System.Globalization;
using Microsoft.Data.Sqlite;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Time.Testing;
using PitWall.Business.Leagues;
using PitWall.Business.Predictions;
using PitWall.Data;
using PitWall.Data.Entities;
using PitWall.Data.Leagues;
using PitWall.Data.Predictions;
using PitWall.Data.Races;

namespace PitWall.Tests.Business;

public sealed class LeagueRaceTests : IDisposable
{
    private const int UnknownId = 9999;

    private static readonly DateTimeOffset VegasQualifyingStart = new(2026, 11, 21, 4, 0, 0, TimeSpan.Zero);

    private readonly SqliteConnection connection = new("DataSource=:memory:");
    private readonly FakeTimeProvider clock = new(new DateTimeOffset(2026, 3, 1, 12, 0, 0, TimeSpan.Zero));
    private readonly User ana = NewUser(1, "Ana");
    private readonly User ivo = NewUser(2, "Ivo");
    private readonly User eva = NewUser(3, "Eva");
    private readonly User nameless = NewUser(4, displayName: null);
    private readonly Driver norris = NewDriver("Lando", "Norris");
    private readonly Driver verstappen = NewDriver("Max", "Verstappen");
    private readonly Driver albon = NewDriver("Alexander", "Albon");
    private readonly Driver leclerc = NewDriver("Charles", "Leclerc");
    private readonly Driver russell = NewDriver("George", "Russell");
    private readonly Race vegas = NewRace(
        "Las Vegas Grand Prix",
        round: 21,
        (SessionType.Qualifying, VegasQualifyingStart),
        (SessionType.Race, new(2026, 11, 22, 4, 0, 0, TimeSpan.Zero)));

    private readonly Race shanghai = NewRace(
        "Chinese Grand Prix",
        round: 2,
        (SessionType.SprintQualifying, new(2026, 3, 13, 7, 30, 0, TimeSpan.Zero)),
        (SessionType.Sprint, new(2026, 3, 14, 3, 0, 0, TimeSpan.Zero)),
        (SessionType.Qualifying, new(2026, 3, 14, 7, 0, 0, TimeSpan.Zero)),
        (SessionType.Race, new(2026, 3, 15, 7, 0, 0, TimeSpan.Zero)));

    private readonly Race cancelledRace = NewRace("Imola Grand Prix", round: 7);

    public LeagueRaceTests()
    {
        connection.Open();
        cancelledRace.IsCancelled = true;
        using var db = NewContext();
        db.Database.EnsureCreated();
        db.Users.AddRange(ana, ivo, eva, nameless);
        db.Drivers.AddRange(norris, verstappen, albon, leclerc, russell);
        db.Races.AddRange(vegas, shanghai, cancelledRace);
        db.SaveChanges();
    }

    private Driver[] AnaDrivers => [norris, verstappen, albon, leclerc, russell];

    private Driver[] IvoDrivers => [russell, leclerc, norris, verstappen, albon];

    private MemberPicks AnaPicks => PicksOf(AnaDrivers);

    private MemberPicks IvoPicks => PicksOf(IvoDrivers);

    public void Dispose() => connection.Dispose();

    [Fact]
    public async Task BeforeMainQualifyingShowsOnlyWhoHasEnteredPrediction()
    {
        var league = await AddLeagueAsync(eva, ivo, ana);
        await AddPredictionAsync(ana, vegas, AnaDrivers);
        await AddPredictionAsync(ivo, vegas, IvoDrivers);
        clock.SetUtcNow(VegasQualifyingStart.AddTicks(-1));

        var race = await GetRaceAsync(ana, league, vegas);

        Assert.Equal(LeagueRaceStatus.Open, race.Status);
        Assert.Equal(
            [
                new MemberRace(ana.Id, "Ana", IsCurrentUser: true, HasPrediction: true, Picks: null, Points: null),
                new MemberRace(ivo.Id, "Ivo", IsCurrentUser: false, HasPrediction: true, Picks: null, Points: null),
                new MemberRace(eva.Id, "Eva", IsCurrentUser: false, HasPrediction: false, Picks: null, Points: null),
            ],
            race.Members);
    }

    [Theory]
    [InlineData(0)]
    [InlineData(48)]
    public async Task FromMainQualifyingShowsEveryPredictionWhileAwaitingResults(int hoursAfterQualifyingStart)
    {
        var league = await AddLeagueAsync(eva, ivo, ana);
        await AddPredictionAsync(ana, vegas, AnaDrivers);
        await AddPredictionAsync(ivo, vegas, IvoDrivers);
        clock.SetUtcNow(VegasQualifyingStart.AddHours(hoursAfterQualifyingStart));

        var race = await GetRaceAsync(ana, league, vegas);

        Assert.Equal(LeagueRaceStatus.AwaitingResults, race.Status);
        Assert.Equal(
            [
                new MemberRace(ana.Id, "Ana", IsCurrentUser: true, HasPrediction: true, AnaPicks, Points: null),
                new MemberRace(ivo.Id, "Ivo", IsCurrentUser: false, HasPrediction: true, IvoPicks, Points: null),
                new MemberRace(eva.Id, "Eva", IsCurrentUser: false, HasPrediction: false, Picks: null, Points: null),
            ],
            race.Members);
    }

    [Theory]
    [InlineData("2026-03-13T07:30:00Z", LeagueRaceStatus.Open)]
    [InlineData("2026-03-14T06:59:59Z", LeagueRaceStatus.Open)]
    [InlineData("2026-03-14T07:00:00Z", LeagueRaceStatus.AwaitingResults)]
    public async Task SprintWeekendShowsPredictionsOnlyFromMainQualifying(string now, LeagueRaceStatus expected)
    {
        var league = await AddLeagueAsync(ana, ivo);
        await AddPredictionAsync(ivo, shanghai, IvoDrivers);
        clock.SetUtcNow(DateTimeOffset.Parse(now, CultureInfo.InvariantCulture));

        var race = await GetRaceAsync(ana, league, shanghai);

        Assert.Equal(expected, race.Status);
        Assert.Equal(expected == LeagueRaceStatus.Open ? null : IvoPicks, MemberOf(race, ivo).Picks);
    }

    [Fact]
    public async Task ScoredRaceRanksMembersByPointsOfThatRaceOnly()
    {
        var league = await AddLeagueAsync(nameless, eva, ivo, ana);
        await AddPredictionAsync(ana, vegas, AnaDrivers, 0, 5, 2, 0, 0);
        await AddPredictionAsync(ana, shanghai, AnaDrivers, 3, 15, 0, 5, 2);
        await AddPredictionAsync(ivo, vegas, IvoDrivers, 3, 10, 0, 0, 2);
        await AddPredictionAsync(nameless, vegas, IvoDrivers, 0, 5, 2, 0, 0);
        await AddResultsAsync(vegas);
        clock.SetUtcNow(VegasQualifyingStart.AddDays(2));

        var race = await GetRaceAsync(ana, league, vegas);

        Assert.Equal(LeagueRaceStatus.Scored, race.Status);
        Assert.Equal(
            [
                new MemberRace(ivo.Id, "Ivo", IsCurrentUser: false, HasPrediction: true, IvoPicks, Points: 15),
                new MemberRace(ana.Id, "Ana", IsCurrentUser: true, HasPrediction: true, AnaPicks, Points: 7),
                new MemberRace(nameless.Id, DisplayName: null, IsCurrentUser: false, HasPrediction: true, IvoPicks, Points: 7),
                new MemberRace(eva.Id, "Eva", IsCurrentUser: false, HasPrediction: false, Picks: null, Points: 0),
            ],
            race.Members);
    }

    [Fact]
    public async Task RaceWithResultsIsLockedWhenTheClockIsBeforeQualifying()
    {
        var league = await AddLeagueAsync(ana, ivo);
        await AddPredictionAsync(ivo, vegas, IvoDrivers, 0, 0, 0, 0, 0);
        await AddResultsAsync(vegas);
        clock.SetUtcNow(VegasQualifyingStart.AddDays(-1));

        var race = await GetRaceAsync(ana, league, vegas);

        Assert.Equal(LeagueRaceStatus.Scored, race.Status);
        Assert.Equal((IvoPicks, 0), (MemberOf(race, ivo).Picks, MemberOf(race, ivo).Points));
    }

    [Fact]
    public async Task AwaitsResultsUntilEveryPredictionOfTheLeagueIsScored()
    {
        var league = await AddLeagueAsync(eva, ivo, ana);
        await AddPredictionAsync(ana, vegas, AnaDrivers);
        await AddPredictionAsync(ivo, vegas, IvoDrivers, 3, 10);
        await AddResultsAsync(vegas);

        var race = await GetRaceAsync(ana, league, vegas);

        Assert.Equal(LeagueRaceStatus.AwaitingResults, race.Status);
        Assert.Equal(
            [(ana.Id, AnaPicks, null), (ivo.Id, IvoPicks, null), (eva.Id, null, null)],
            race.Members.Select(m => (m.UserId, m.Picks, m.Points)));
    }

    [Fact]
    public async Task RaceWithResultsAndWithoutPredictionsIsScoredWithZeroPoints()
    {
        var league = await AddLeagueAsync(ivo, ana);
        await AddResultsAsync(vegas);

        var race = await GetRaceAsync(ana, league, vegas);

        Assert.Equal(LeagueRaceStatus.Scored, race.Status);
        Assert.Equal(
            [(ana.Id, false, 0), (ivo.Id, false, 0)],
            race.Members.Select(m => (m.UserId, m.HasPrediction, m.Points)));
    }

    [Fact]
    public async Task PredictionsOutsideTheLeagueAreNotIncluded()
    {
        var league = await AddLeagueAsync(ana, ivo);
        await AddLeagueAsync(ana, eva);
        await AddPredictionAsync(ana, vegas, AnaDrivers, 3);
        await AddPredictionAsync(eva, vegas, IvoDrivers);
        await AddResultsAsync(vegas);

        var race = await GetRaceAsync(ana, league, vegas);

        Assert.Equal(LeagueRaceStatus.Scored, race.Status);
        Assert.Equal([(ana.Id, 3), (ivo.Id, 0)], race.Members.Select(m => (m.UserId, m.Points)));
    }

    [Fact]
    public async Task PredictionForAnotherRaceDoesNotCountAsEntered()
    {
        var league = await AddLeagueAsync(ana, ivo);
        await AddPredictionAsync(ivo, shanghai, IvoDrivers);

        var race = await GetRaceAsync(ana, league, vegas);

        Assert.False(MemberOf(race, ivo).HasPrediction);
    }

    [Fact]
    public async Task MarksOnlyTheAskingUser()
    {
        var league = await AddLeagueAsync(ana, ivo, eva);

        var race = await GetRaceAsync(ivo, league, vegas);

        Assert.Equal(ivo.Id, Assert.Single(race.Members, m => m.IsCurrentUser).UserId);
    }

    [Fact]
    public async Task ReturnsTheNameOfTheRace()
    {
        var league = await AddLeagueAsync(ana);

        var race = await GetRaceAsync(ana, league, vegas);

        Assert.Equal("Las Vegas Grand Prix", race.RaceName);
    }

    [Fact]
    public async Task PicksKeepTheNamesOfDriversWhoAreNoLongerActive()
    {
        var league = await AddLeagueAsync(ana, ivo);
        await AddPredictionAsync(ivo, vegas, IvoDrivers);
        await using (var db = NewContext())
        {
            await db.Drivers.ExecuteUpdateAsync(
                d => d.SetProperty(x => x.IsActive, false), TestContext.Current.CancellationToken);
        }

        clock.SetUtcNow(VegasQualifyingStart);

        var race = await GetRaceAsync(ana, league, vegas);

        Assert.Equal(IvoPicks, MemberOf(race, ivo).Picks);
    }

    [Fact]
    public async Task OpenRaceListsAtMostTheMaximumNumberOfMembers()
    {
        var league = await AddLeagueAsync([ana, .. await AddManyUsersAsync()]);

        var race = await GetRaceAsync(ana, league, vegas);

        Assert.Equal(LeagueRepository.MaxListedMembers, race.Members.Count);
    }

    [Fact]
    public async Task ScoredRaceOfALargeLeagueListsTheBestMembers()
    {
        var users = await AddManyUsersAsync();
        var league = await AddLeagueAsync([ana, .. users]);
        await AddPredictionAsync(users[^1], vegas, IvoDrivers, 3);
        await AddResultsAsync(vegas);

        var race = await GetRaceAsync(ana, league, vegas);

        Assert.Equal(LeagueRepository.MaxListedMembers, race.Members.Count);
        Assert.Equal((users[^1].Id, 3), (race.Members[0].UserId, race.Members[0].Points));
    }

    [Theory]
    [InlineData(true, true)]
    [InlineData(true, false)]
    [InlineData(false, true)]
    [InlineData(false, false)]
    public async Task ReturnsNotMemberBeforeLookingAtTheRace(bool leagueExists, bool raceExists)
    {
        var league = await AddLeagueAsync(ana);
        await AddLeagueAsync(ivo);

        var result = await FindRaceAsync(ivo, leagueExists ? league.Id : UnknownId, raceExists ? vegas.Id : UnknownId);

        Assert.Equal(new GetLeagueRaceResult(GetLeagueRaceStatus.NotMember), result);
    }

    [Theory]
    [InlineData(true)]
    [InlineData(false)]
    public async Task ReturnsRaceNotFoundForUnknownOrCancelledRace(bool isCancelled)
    {
        var league = await AddLeagueAsync(ana);

        var result = await FindRaceAsync(ana, league.Id, isCancelled ? cancelledRace.Id : UnknownId);

        Assert.Equal(new GetLeagueRaceResult(GetLeagueRaceStatus.RaceNotFound), result);
    }

    private PitWallDbContext NewContext() =>
        new(new DbContextOptionsBuilder<PitWallDbContext>().UseSqlite(connection).Options);

    private async Task<GetLeagueRaceResult> FindRaceAsync(User user, int leagueId, int raceId)
    {
        await using var db = NewContext();
        var service = new LeagueRaceService(
            new LeagueRepository(db),
            new RaceRepository(db),
            new PredictionRepository(db),
            new DriverRepository(db),
            new LockPolicy(clock));
        return await service.GetAsync(user.Id, leagueId, raceId, TestContext.Current.CancellationToken);
    }

    private async Task<LeagueRace> GetRaceAsync(User user, League league, Race race)
    {
        var result = await FindRaceAsync(user, league.Id, race.Id);
        Assert.Equal(GetLeagueRaceStatus.Found, result.Status);
        Assert.NotNull(result.Race);
        return result.Race;
    }

    private static MemberRace MemberOf(LeagueRace race, User user) =>
        Assert.Single(race.Members, m => m.UserId == user.Id);

    private async Task<League> AddLeagueAsync(params User[] members)
    {
        var league = new League { Name = "Ekipa", InviteCode = Guid.NewGuid().ToString("N")[..League.InviteCodeLength] };
        await using var db = NewContext();
        db.Leagues.Add(league);
        await db.SaveChangesAsync(TestContext.Current.CancellationToken);
        foreach (var member in members)
        {
            db.Memberships.Add(new Membership { LeagueId = league.Id, UserId = member.Id });
            await db.SaveChangesAsync(TestContext.Current.CancellationToken);
        }

        return league;
    }

    private async Task<User[]> AddManyUsersAsync()
    {
        var users = Enumerable.Range(10, LeagueRepository.MaxListedMembers).Select(id => NewUser(id, $"Igrač {id}")).ToArray();
        await using var db = NewContext();
        db.Users.AddRange(users);
        await db.SaveChangesAsync(TestContext.Current.CancellationToken);
        return users;
    }

    private async Task AddPredictionAsync(User user, Race race, Driver[] drivers, params int[] points)
    {
        await using var db = NewContext();
        db.Predictions.Add(new Prediction
        {
            UserId = user.Id,
            RaceId = race.Id,
            PoleDriverId = drivers[0].Id,
            FirstDriverId = drivers[1].Id,
            SecondDriverId = drivers[2].Id,
            ThirdDriverId = drivers[3].Id,
            FastestLapDriverId = drivers[4].Id,
            Scores = points.Select((p, i) => new PredictionScore { Rule = (ScoringRule)i, Points = p }).ToList(),
        });
        await db.SaveChangesAsync(TestContext.Current.CancellationToken);
    }

    private async Task AddResultsAsync(Race race)
    {
        await using var db = NewContext();
        await db.Races.Where(r => r.Id == race.Id).ExecuteUpdateAsync(
            r => r.SetProperty(x => x.PoleDriverId, norris.Id), TestContext.Current.CancellationToken);
    }

    private static MemberPicks PicksOf(Driver[] drivers)
    {
        var names = drivers.Select(d => new DriverSummary(d.Id, d.GivenName, d.FamilyName)).ToArray();
        return new MemberPicks(names[0], names[1], names[2], names[3], names[4]);
    }

    private static User NewUser(int id, string? displayName) =>
        new()
        {
            Id = id,
            FirebaseUid = $"uid-{id}",
            Email = $"player{id}@example.com",
            DisplayName = displayName,
            CreatedAt = new DateTimeOffset(2026, 3, 1, 12, 0, 0, TimeSpan.Zero),
        };

    private static Driver NewDriver(string givenName, string familyName) =>
        new()
        {
            JolpicaId = familyName,
            GivenName = givenName,
            FamilyName = familyName,
            Nationality = "Test",
            IsActive = true,
        };

    private static Race NewRace(string name, int round, params (SessionType Type, DateTimeOffset StartsAt)[] sessions) =>
        new()
        {
            Season = 2026,
            CircuitId = name,
            Round = round,
            Name = name,
            CircuitName = name,
            Locality = name,
            Country = name,
            Sessions = [.. sessions.Select(s => new Session { Type = s.Type, StartsAt = s.StartsAt })],
        };
}
