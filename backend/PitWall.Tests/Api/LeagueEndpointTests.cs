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

    private HttpClient ClientFor(string uid) => factory.CreateClient().Authenticate(TestAuthentication.CreateToken(uid));

    private static Task<HttpResponseMessage> CreateAsync(HttpClient client, string? name) =>
        client.PostAsJsonAsync(Leagues, new { name }, TestContext.Current.CancellationToken);

    private static async Task<List<string?>> GetNamesAsync(HttpClient client)
    {
        var body = await client.GetFromJsonAsync<JsonElement>(Leagues, TestContext.Current.CancellationToken);
        return body.EnumerateArray().Select(l => l.GetProperty("name").GetString()).ToList();
    }
}
