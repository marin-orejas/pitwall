using System.Net;
using System.Net.Http.Json;
using System.Text.Json;
using Microsoft.EntityFrameworkCore;
using PitWall.Api.RateLimiting;
using PitWall.Business.Leagues;
using PitWall.Data.Entities;

namespace PitWall.Tests.Api;

public sealed class LeagueEndpointTests : IDisposable
{
    private static readonly Uri Leagues = new("/api/leagues", UriKind.Relative);

    private readonly PitWallApiFactory factory = new();

    public void Dispose() => factory.Dispose();

    [Fact]
    public async Task CreatedLeagueHasTrimmedNameAndInviteCode()
    {
        using var client = ClientFor("ana");

        var response = await CreateAsync(client, "  Nedjeljna liga ");

        Assert.Equal(HttpStatusCode.Created, response.StatusCode);
        var league = await response.Content.ReadFromJsonAsync<JsonElement>(TestContext.Current.CancellationToken);
        Assert.Equal("Nedjeljna liga", league.GetProperty("name").GetString());
        var inviteCode = league.GetProperty("inviteCode").GetString()!;
        Assert.Equal(League.InviteCodeLength, inviteCode.Length);
        Assert.All(inviteCode, c => Assert.Contains(c, LeagueService.InviteCodeAlphabet));
    }

    [Fact]
    public async Task CreatorIsTheOnlyMember()
    {
        using var client = ClientFor("ana");

        await CreateAsync(client, "Nedjeljna liga");

        var user = await factory.QueryAsync(db => db.Users.SingleAsync(TestContext.Current.CancellationToken));
        var membership = await factory.QueryAsync(db => db.Memberships.SingleAsync(TestContext.Current.CancellationToken));
        Assert.Equal(user.Id, membership.UserId);
    }

    [Fact]
    public async Task EveryLeagueGetsItsOwnInviteCode()
    {
        using var client = ClientFor("ana");
        await CreateAsync(client, "Nedjeljna liga");
        await CreateAsync(client, "Nedjeljna liga");

        var codes = await factory.QueryAsync(db =>
            db.Leagues.Select(l => l.InviteCode).ToListAsync(TestContext.Current.CancellationToken));

        Assert.Equal(2, codes.Distinct().Count());
    }

    [Fact]
    public async Task ListHoldsOnlyLeaguesOfTheUserByName()
    {
        using var ana = ClientFor("ana");
        using var ivo = ClientFor("ivo");
        await CreateAsync(ana, "Ured");
        await CreateAsync(ivo, "Faks");
        await CreateAsync(ana, "Obitelj");

        Assert.Equal(["Obitelj", "Ured"], await GetNamesAsync(ana));
        Assert.Equal(["Faks"], await GetNamesAsync(ivo));
    }

    [Fact]
    public async Task ListIsEmptyWithoutLeagues()
    {
        using var client = ClientFor("ana");

        Assert.Empty(await GetNamesAsync(client));
    }

    [Theory]
    [InlineData(null)]
    [InlineData("")]
    [InlineData("   ")]
    [InlineData("123456789012345678901234567890123456789012345678901")]
    [InlineData("Nedjeljna\u0000liga")]
    [InlineData("Nedjeljna\nliga")]
    public async Task RejectsInvalidName(string? name)
    {
        using var client = ClientFor("ana");

        var response = await CreateAsync(client, name);

        Assert.Equal(HttpStatusCode.BadRequest, response.StatusCode);
        var body = await response.Content.ReadFromJsonAsync<JsonElement>(TestContext.Current.CancellationToken);
        Assert.Equal(["Name"], body.GetProperty("errors").EnumerateObject().Select(e => e.Name));
        Assert.False(await factory.QueryAsync(db => db.Leagues.AnyAsync(TestContext.Current.CancellationToken)));
    }

    [Fact]
    public async Task Returns401WithoutToken()
    {
        using var client = factory.CreateClient();

        var list = await client.GetAsync(Leagues, TestContext.Current.CancellationToken);
        var create = await CreateAsync(client, "Nedjeljna liga");

        Assert.Equal((HttpStatusCode.Unauthorized, HttpStatusCode.Unauthorized), (list.StatusCode, create.StatusCode));
    }

    [Fact]
    public async Task LimitsCreatedLeaguesPerUser()
    {
        using var client = ClientFor("ana");
        for (var i = 0; i < WriteRateLimit.WritesPerMinute; i++)
        {
            Assert.Equal(HttpStatusCode.Created, (await CreateAsync(client, $"Liga {i}")).StatusCode);
        }

        var overLimit = await CreateAsync(client, "Previše");

        Assert.Equal(HttpStatusCode.TooManyRequests, overLimit.StatusCode);
    }

    [Fact]
    public async Task JoiningAddsTheLeagueToTheListOfTheUser()
    {
        using var ana = ClientFor("ana");
        using var ivo = ClientFor("ivo");
        var inviteCode = await CreateAndGetCodeAsync(ana, "Nedjeljna liga");

        var response = await JoinAsync(ivo, inviteCode);

        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
        var league = await response.Content.ReadFromJsonAsync<JsonElement>(TestContext.Current.CancellationToken);
        Assert.Equal("Nedjeljna liga", league.GetProperty("name").GetString());
        Assert.Equal(["Nedjeljna liga"], await GetNamesAsync(ivo));
        Assert.Equal(["Nedjeljna liga"], await GetNamesAsync(ana));
    }

    [Fact]
    public async Task JoiningIgnoresTheCaseOfTheInviteCode()
    {
        using var ana = ClientFor("ana");
        using var ivo = ClientFor("ivo");
        var inviteCode = await CreateAndGetCodeAsync(ana, "Nedjeljna liga");

        var response = await JoinAsync(ivo, inviteCode.ToLowerInvariant());

        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
    }

    [Theory]
    [InlineData("AAAAAAAA")]
    [InlineData("ABC")]
    public async Task JoiningReturns404ForAnUnknownInviteCode(string inviteCode)
    {
        using var client = ClientFor("ivo");

        var response = await JoinAsync(client, inviteCode);

        Assert.Equal(HttpStatusCode.NotFound, response.StatusCode);
        Assert.False(await factory.QueryAsync(db => db.Memberships.AnyAsync(TestContext.Current.CancellationToken)));
    }

    [Fact]
    public async Task JoiningAgainReturns409WithoutASecondMembership()
    {
        using var ana = ClientFor("ana");
        using var ivo = ClientFor("ivo");
        var inviteCode = await CreateAndGetCodeAsync(ana, "Nedjeljna liga");
        await JoinAsync(ivo, inviteCode);

        var memberAgain = await JoinAsync(ivo, inviteCode);
        var creatorAgain = await JoinAsync(ana, inviteCode);

        Assert.Equal((HttpStatusCode.Conflict, HttpStatusCode.Conflict), (memberAgain.StatusCode, creatorAgain.StatusCode));
        Assert.Equal(2, await factory.QueryAsync(db => db.Memberships.CountAsync(TestContext.Current.CancellationToken)));
    }

    [Theory]
    [InlineData(null)]
    [InlineData("")]
    [InlineData("ABCD23456")]
    [InlineData("ABCD\u0000234")]
    public async Task JoiningRejectsAnInvalidInviteCode(string? inviteCode)
    {
        using var client = ClientFor("ivo");

        var response = await JoinAsync(client, inviteCode);

        Assert.Equal(HttpStatusCode.BadRequest, response.StatusCode);
        var body = await response.Content.ReadFromJsonAsync<JsonElement>(TestContext.Current.CancellationToken);
        Assert.Equal(["InviteCode"], body.GetProperty("errors").EnumerateObject().Select(e => e.Name));
    }

    [Fact]
    public async Task JoiningReturns401WithoutToken()
    {
        using var client = factory.CreateClient();

        var response = await JoinAsync(client, "ABCD2345");

        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }

    [Fact]
    public async Task LimitsJoinAttemptsPerUser()
    {
        using var ana = ClientFor("ana");
        using var ivo = ClientFor("ivo");
        for (var i = 0; i < WriteRateLimit.JoinsPerMinute; i++)
        {
            Assert.Equal(HttpStatusCode.NotFound, (await JoinAsync(ivo, "AAAAAAAA")).StatusCode);
        }

        var overLimit = await JoinAsync(ivo, "AAAAAAAA");
        var otherUser = await JoinAsync(ana, "AAAAAAAA");

        Assert.Equal((HttpStatusCode.TooManyRequests, HttpStatusCode.NotFound), (overLimit.StatusCode, otherUser.StatusCode));
    }

    [Fact]
    public async Task StandingsListTheMembersWithoutTheirEmailAddresses()
    {
        using var ana = factory.CreateClient().Authenticate(TestAuthentication.CreateToken("ana", "ana@example.com", "Ana"));
        using var ivo = factory.CreateClient().Authenticate(TestAuthentication.CreateToken("ivo", "ivo@example.com"));
        var inviteCode = await CreateAndGetCodeAsync(ana, "Nedjeljna liga");
        await JoinAsync(ivo, inviteCode);
        var users = await factory.QueryAsync(db =>
            db.Users.ToDictionaryAsync(u => u.FirebaseUid, u => u.Id, TestContext.Current.CancellationToken));

        var response = await GetStandingsAsync(ivo, await GetLeagueIdAsync());

        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
        var body = await response.Content.ReadFromJsonAsync<JsonElement>(TestContext.Current.CancellationToken);
        var expected = JsonSerializer.SerializeToElement(new
        {
            leagueName = "Nedjeljna liga",
            hasScores = false,
            standings = new[]
            {
                new { userId = users["ana"], displayName = (string?)"Ana", position = 1, points = 0, isCurrentUser = false },
                new { userId = users["ivo"], displayName = (string?)null, position = 1, points = 0, isCurrentUser = true },
            },
        });
        Assert.True(JsonElement.DeepEquals(expected, body), body.ToString());
    }

    [Fact]
    public async Task StandingsReturn403ForANonMember()
    {
        using var ana = ClientFor("ana");
        using var ivo = ClientFor("ivo");
        await CreateAsync(ana, "Nedjeljna liga");
        var leagueId = await GetLeagueIdAsync();

        var response = await GetStandingsAsync(ivo, leagueId);
        var unknownLeague = await GetStandingsAsync(ivo, leagueId + 1);

        Assert.Equal((HttpStatusCode.Forbidden, HttpStatusCode.Forbidden), (response.StatusCode, unknownLeague.StatusCode));
        Assert.DoesNotContain("Nedjeljna liga", await response.Content.ReadAsStringAsync(TestContext.Current.CancellationToken));
    }

    [Fact]
    public async Task StandingsReturn401WithoutToken()
    {
        using var client = factory.CreateClient();

        var response = await GetStandingsAsync(client, 1);

        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }

    private static Task<HttpResponseMessage> GetStandingsAsync(HttpClient client, int leagueId) =>
        client.GetAsync(
            new Uri($"/api/leagues/{leagueId}/standings", UriKind.Relative), TestContext.Current.CancellationToken);

    private Task<int> GetLeagueIdAsync() =>
        factory.QueryAsync(db => db.Leagues.Select(l => l.Id).SingleAsync(TestContext.Current.CancellationToken));

    private static Task<HttpResponseMessage> JoinAsync(HttpClient client, string? inviteCode) =>
        client.PostAsJsonAsync(
            new Uri("/api/leagues/join", UriKind.Relative), new { inviteCode }, TestContext.Current.CancellationToken);

    private static async Task<string> CreateAndGetCodeAsync(HttpClient client, string name)
    {
        var response = await CreateAsync(client, name);
        var league = await response.Content.ReadFromJsonAsync<JsonElement>(TestContext.Current.CancellationToken);
        return league.GetProperty("inviteCode").GetString()!;
    }

    private HttpClient ClientFor(string uid) => factory.CreateClient().Authenticate(TestAuthentication.CreateToken(uid));

    private static Task<HttpResponseMessage> CreateAsync(HttpClient client, string? name) =>
        client.PostAsJsonAsync(Leagues, new { name }, TestContext.Current.CancellationToken);

    private static async Task<List<string?>> GetNamesAsync(HttpClient client)
    {
        var body = await client.GetFromJsonAsync<JsonElement>(Leagues, TestContext.Current.CancellationToken);
        return body.EnumerateArray().Select(l => l.GetProperty("name").GetString()).ToList();
    }
}
