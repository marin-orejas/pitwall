using Microsoft.Data.Sqlite;
using Microsoft.EntityFrameworkCore;
using PitWall.Business.Leagues;
using PitWall.Data;
using PitWall.Data.Entities;
using PitWall.Data.Leagues;

namespace PitWall.Tests.Business;

public sealed class LeagueStandingsTests : IDisposable
{
    private const int UnknownLeagueId = 999;

    private readonly SqliteConnection connection = new("DataSource=:memory:");
    private readonly User ana = NewUser(1, "Ana");
    private readonly User ivo = NewUser(2, "Ivo");
    private readonly User eva = NewUser(3, "Eva");
    private readonly User nameless = NewUser(4, displayName: null);
    private readonly Race vegas = NewRace("vegas", round: 21);
    private readonly Race qatar = NewRace("losail", round: 22);
    private readonly Driver driver = new()
    {
        JolpicaId = "norris",
        GivenName = "Lando",
        FamilyName = "Norris",
        Nationality = "British",
        IsActive = true,
    };

    public LeagueStandingsTests()
    {
        connection.Open();
        using var db = NewContext();
        db.Database.EnsureCreated();
        db.Users.AddRange(ana, ivo, eva, nameless);
        db.Races.AddRange(vegas, qatar);
        db.Drivers.Add(driver);
        db.SaveChanges();
    }

    public void Dispose() => connection.Dispose();

    [Fact]
    public async Task RanksMembersByTotalPointsOverAllRaces()
    {
        var league = await AddLeagueAsync("Ekipa", ana, ivo, eva);
        await AddPredictionAsync(ana, vegas, 3, 5);
        await AddPredictionAsync(ivo, vegas, 0, 5, 2);
        await AddPredictionAsync(ivo, qatar, 3, 10);
        await AddPredictionAsync(eva, qatar, 3, 15, 0, 5, 2);

        var standings = await GetStandingsAsync(ana, league);

        Assert.Equal(
            [(eva.Id, 1, 25), (ivo.Id, 2, 20), (ana.Id, 3, 8)],
            standings.Standings.Select(s => (s.UserId, s.Position, s.Points)));
    }

    [Fact]
    public async Task MemberWithoutPredictionsIsListedWithZeroPoints()
    {
        var league = await AddLeagueAsync("Ekipa", ana, ivo);
        await AddPredictionAsync(ivo, vegas, 3);

        var standings = await GetStandingsAsync(ana, league);

        Assert.Equal([(ivo.Id, 3), (ana.Id, 0)], standings.Standings.Select(s => (s.UserId, s.Points)));
    }

    [Fact]
    public async Task MarksOnlyTheRowOfTheAskingUser()
    {
        var league = await AddLeagueAsync("Ekipa", ana, ivo, eva);
        await AddPredictionAsync(eva, vegas, 3);

        var standings = await GetStandingsAsync(ivo, league);

        Assert.Equal(ivo.Id, Assert.Single(standings.Standings, s => s.IsCurrentUser).UserId);
    }

    [Theory]
    [InlineData(new[] { 10, 10, 5, 2 }, new[] { 1, 1, 3, 4 })]
    [InlineData(new[] { 10, 5, 5, 2 }, new[] { 1, 2, 2, 4 })]
    [InlineData(new[] { 5, 5, 5, 2 }, new[] { 1, 1, 1, 4 })]
    public async Task EqualPointsShareThePositionAndTheNextOneSkips(int[] points, int[] positions)
    {
        var league = await AddLeagueAsync("Ekipa", ana, ivo, eva, nameless);
        await AddPredictionAsync(ana, vegas, points[0]);
        await AddPredictionAsync(ivo, vegas, points[1]);
        await AddPredictionAsync(eva, vegas, points[2]);
        await AddPredictionAsync(nameless, vegas, points[3]);

        var standings = await GetStandingsAsync(ana, league);

        Assert.Equal(positions, standings.Standings.Select(s => s.Position));
    }

    [Fact]
    public async Task MembersWithEqualPointsAreOrderedByUserId()
    {
        var league = await AddLeagueAsync("Ekipa", eva, ivo, ana);
        await AddPredictionAsync(eva, vegas, 5);
        await AddPredictionAsync(ivo, vegas, 5);
        await AddPredictionAsync(ana, vegas, 5);

        var standings = await GetStandingsAsync(eva, league);

        Assert.Equal([ana.Id, ivo.Id, eva.Id], standings.Standings.Select(s => s.UserId));
    }

    [Fact]
    public async Task LeagueWithoutScoresHasAllMembersAtZeroPoints()
    {
        var league = await AddLeagueAsync("Ekipa", ana, ivo);
        await AddPredictionAsync(ana, vegas);

        var standings = await GetStandingsAsync(ana, league);

        Assert.False(standings.HasScores);
        Assert.Equal([(ana.Id, 1, 0), (ivo.Id, 1, 0)], standings.Standings.Select(s => (s.UserId, s.Position, s.Points)));
    }

    [Fact]
    public async Task HasScoresWhenEveryScoreIsZero()
    {
        var league = await AddLeagueAsync("Ekipa", ana, ivo);
        await AddPredictionAsync(ivo, vegas, 0, 0, 0, 0, 0);

        var standings = await GetStandingsAsync(ana, league);

        Assert.True(standings.HasScores);
    }

    [Fact]
    public async Task ScoresOutsideTheLeagueDoNotCount()
    {
        var league = await AddLeagueAsync("Ekipa", ana, ivo);
        await AddLeagueAsync("Obitelj", ana, eva);
        await AddPredictionAsync(eva, vegas, 3, 15);

        var standings = await GetStandingsAsync(ana, league);

        Assert.False(standings.HasScores);
        Assert.Equal([ana.Id, ivo.Id], standings.Standings.Select(s => s.UserId));
    }

    [Fact]
    public async Task MemberOfTwoLeaguesHasTheSamePointsInBoth()
    {
        var team = await AddLeagueAsync("Ekipa", ana, ivo);
        var family = await AddLeagueAsync("Obitelj", ana, eva);
        await AddPredictionAsync(ana, vegas, 3, 5);
        await AddPredictionAsync(ana, qatar, 0, 10);
        await AddPredictionAsync(eva, vegas, 2);

        var inTeam = await GetStandingsAsync(ana, team);
        var inFamily = await GetStandingsAsync(ana, family);

        Assert.Equal(18, Assert.Single(inTeam.Standings, s => s.UserId == ana.Id).Points);
        Assert.Equal(18, Assert.Single(inFamily.Standings, s => s.UserId == ana.Id).Points);
    }

    [Fact]
    public async Task DisplayNameIsNullForMemberWithoutName()
    {
        var league = await AddLeagueAsync("Ekipa", ana, nameless);

        var standings = await GetStandingsAsync(ana, league);

        Assert.Equal(["Ana", null], standings.Standings.Select(s => s.DisplayName));
    }

    [Fact]
    public async Task ReturnsTheNameOfTheLeague()
    {
        await AddLeagueAsync("Ekipa", ana);
        var family = await AddLeagueAsync("Obitelj", ana);

        var standings = await GetStandingsAsync(ana, family);

        Assert.Equal("Obitelj", standings.LeagueName);
    }

    [Fact]
    public async Task ListsOnlyTheBestMembersOfALargeLeague()
    {
        var members = Enumerable.Range(10, LeagueRepository.MaxListedMembers).Select(id => NewUser(id, $"Igrač {id}")).ToArray();
        await using (var db = NewContext())
        {
            db.Users.AddRange(members);
            await db.SaveChangesAsync(TestContext.Current.CancellationToken);
        }

        var league = await AddLeagueAsync("Ekipa", [.. members, ana]);
        await AddPredictionAsync(members[^1], vegas, 5);

        var standings = await GetStandingsAsync(ana, league);

        Assert.Equal(LeagueRepository.MaxListedMembers, standings.Standings.Count);
        Assert.Equal(members[^1].Id, standings.Standings[0].UserId);
    }

    [Fact]
    public async Task ReturnsNullWhenTheUserIsNotMember()
    {
        var league = await AddLeagueAsync("Ekipa", ana);
        await AddLeagueAsync("Obitelj", ivo);

        Assert.Null(await FindStandingsAsync(ivo, league.Id));
    }

    [Fact]
    public async Task ReturnsNullWhenTheLeagueDoesNotExist()
    {
        await AddLeagueAsync("Ekipa", ana);

        Assert.Null(await FindStandingsAsync(ana, UnknownLeagueId));
    }

    private PitWallDbContext NewContext() =>
        new(new DbContextOptionsBuilder<PitWallDbContext>().UseSqlite(connection).Options);

    private async Task<LeagueStandings?> FindStandingsAsync(User user, int leagueId)
    {
        await using var db = NewContext();
        var service = new LeagueService(new LeagueRepository(db));
        return await service.GetStandingsAsync(user.Id, leagueId, TestContext.Current.CancellationToken);
    }

    private async Task<LeagueStandings> GetStandingsAsync(User user, League league)
    {
        var standings = await FindStandingsAsync(user, league.Id);
        Assert.NotNull(standings);
        return standings;
    }

    private async Task<League> AddLeagueAsync(string name, params User[] members)
    {
        var league = new League { Name = name, InviteCode = name };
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

    private async Task AddPredictionAsync(User user, Race race, params int[] points)
    {
        await using var db = NewContext();
        db.Predictions.Add(new Prediction
        {
            UserId = user.Id,
            RaceId = race.Id,
            PoleDriverId = driver.Id,
            FirstDriverId = driver.Id,
            SecondDriverId = driver.Id,
            ThirdDriverId = driver.Id,
            FastestLapDriverId = driver.Id,
            Scores = points.Select((p, i) => new PredictionScore { Rule = (ScoringRule)i, Points = p }).ToList(),
        });
        await db.SaveChangesAsync(TestContext.Current.CancellationToken);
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

    private static Race NewRace(string circuitId, int round) =>
        new()
        {
            Season = 2026,
            CircuitId = circuitId,
            Round = round,
            Name = circuitId,
            CircuitName = circuitId,
            Locality = circuitId,
            Country = circuitId,
        };
}
