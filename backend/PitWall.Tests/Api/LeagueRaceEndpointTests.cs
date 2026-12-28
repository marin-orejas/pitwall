using System.Net;
using System.Net.Http.Json;
using System.Text.Json;
using Microsoft.EntityFrameworkCore;
using PitWall.Data.Entities;

namespace PitWall.Tests.Api;

public sealed class LeagueRaceEndpointTests : IDisposable
{
    private const int UnknownId = 9999;

    private static readonly DateTimeOffset AbuDhabiQualifyingStart = new(2026, 12, 5, 14, 0, 0, TimeSpan.Zero);

    private readonly PitWallApiFactory factory = new();
    private readonly Race abuDhabi = NewRace("Abu Dhabi Grand Prix", 24);
    private readonly Race cancelledRace = NewRace("Imola Grand Prix", 7);
    private readonly Driver norris = NewDriver("Lando", "Norris");
    private readonly Driver russell = NewDriver("George", "Russell");
    private readonly Driver verstappen = NewDriver("Max", "Verstappen");

    public void Dispose() => factory.Dispose();

    [Fact]
    public async Task HidesPredictionsOfOtherMembersBeforeTheLock()
    {
        var leagueId = await SeedAsync();
        using var ivo = ClientFor("ivo");
        factory.Clock.SetUtcNow(AbuDhabiQualifyingStart.AddSeconds(-1));

        var response = await GetAsync(ivo, leagueId, abuDhabi.Id);

        var body = await response.Content.ReadAsStringAsync(TestContext.Current.CancellationToken);
        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
        Assert.DoesNotContain("Norris", body);
        await AssertBodyAsync(response, "Open", anaPicks: null);
    }

    [Fact]
    public async Task ReturnsPredictionsOfOtherMembersFromTheLock()
    {
        var leagueId = await SeedAsync();
        using var ivo = ClientFor("ivo");
        factory.Clock.SetUtcNow(AbuDhabiQualifyingStart);

        var response = await GetAsync(ivo, leagueId, abuDhabi.Id);

        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
        var anaPicks = new
        {
            pole = DriverJson(norris),
            first = DriverJson(verstappen),
            second = DriverJson(norris),
            third = DriverJson(russell),
            fastestLap = DriverJson(verstappen),
        };
        await AssertBodyAsync(response, "AwaitingResults", anaPicks);
    }

    [Fact]
    public async Task Returns403ForANonMember()
    {
        var leagueId = await SeedAsync();
        using var eva = ClientFor("eva");
        factory.Clock.SetUtcNow(AbuDhabiQualifyingStart);

        var response = await GetAsync(eva, leagueId, abuDhabi.Id);
        var unknownLeague = await GetAsync(eva, UnknownId, abuDhabi.Id);
        var unknownRace = await GetAsync(eva, leagueId, UnknownId);

        Assert.All(
            [response, unknownLeague, unknownRace], r => Assert.Equal(HttpStatusCode.Forbidden, r.StatusCode));
        Assert.DoesNotContain("Norris", await response.Content.ReadAsStringAsync(TestContext.Current.CancellationToken));
    }

    [Fact]
    public async Task Returns404ForUnknownOrCancelledRace()
    {
        var leagueId = await SeedAsync();
        using var ivo = ClientFor("ivo");

        var unknown = await GetAsync(ivo, leagueId, UnknownId);
        var cancelled = await GetAsync(ivo, leagueId, cancelledRace.Id);

        Assert.Equal((HttpStatusCode.NotFound, HttpStatusCode.NotFound), (unknown.StatusCode, cancelled.StatusCode));
    }

    [Fact]
    public async Task Returns401WithoutToken()
    {
        var leagueId = await SeedAsync();
        using var client = factory.CreateClient();

        var response = await GetAsync(client, leagueId, abuDhabi.Id);

        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }

    private static Task<HttpResponseMessage> GetAsync(HttpClient client, int leagueId, int raceId) =>
        client.GetAsync(
            new Uri($"/api/leagues/{leagueId}/races/{raceId}", UriKind.Relative), TestContext.Current.CancellationToken);

    private async Task AssertBodyAsync(HttpResponseMessage response, string status, object? anaPicks)
    {
        var users = await factory.QueryAsync(db =>
            db.Users.ToDictionaryAsync(u => u.FirebaseUid, u => u.Id, TestContext.Current.CancellationToken));
        var expected = JsonSerializer.SerializeToElement(new
        {
            raceName = "Abu Dhabi Grand Prix",
            status,
            members = new[]
            {
                new
                {
                    userId = users["ana"],
                    displayName = (string?)"Ana",
                    isCurrentUser = false,
                    hasPrediction = true,
                    picks = anaPicks,
                    points = (int?)null,
                },
                new
                {
                    userId = users["ivo"],
                    displayName = (string?)null,
                    isCurrentUser = true,
                    hasPrediction = false,
                    picks = (object?)null,
                    points = (int?)null,
                },
            },
        });
        var body = await response.Content.ReadFromJsonAsync<JsonElement>(TestContext.Current.CancellationToken);
        Assert.True(JsonElement.DeepEquals(expected, body), body.ToString());
    }

    private static object DriverJson(Driver driver) =>
        new { id = driver.Id, givenName = driver.GivenName, familyName = driver.FamilyName };

    private HttpClient ClientFor(string uid) =>
        factory.CreateClient().Authenticate(TestAuthentication.CreateToken(uid, $"{uid}@example.com"));

    private Task<int> SeedAsync() =>
        factory.QueryAsync(async db =>
        {
            var ana = NewUser("ana", "Ana");
            var ivo = NewUser("ivo", displayName: null);
            cancelledRace.IsCancelled = true;
            abuDhabi.Sessions.Add(new Session { Type = SessionType.Qualifying, StartsAt = AbuDhabiQualifyingStart });
            db.Users.AddRange(ana, ivo, NewUser("eva", "Eva"));
            db.Races.AddRange(abuDhabi, cancelledRace);
            db.Drivers.AddRange(norris, russell, verstappen);
            await db.SaveChangesAsync(TestContext.Current.CancellationToken);
            var league = new League
            {
                Name = "Nedjeljna liga",
                InviteCode = "ABCD2345",
                Memberships = [new Membership { UserId = ana.Id }, new Membership { UserId = ivo.Id }],
            };
            db.Leagues.Add(league);
            db.Predictions.Add(new Prediction
            {
                UserId = ana.Id,
                RaceId = abuDhabi.Id,
                PoleDriverId = norris.Id,
                FirstDriverId = verstappen.Id,
                SecondDriverId = norris.Id,
                ThirdDriverId = russell.Id,
                FastestLapDriverId = verstappen.Id,
            });
            await db.SaveChangesAsync(TestContext.Current.CancellationToken);
            return league.Id;
        });

    private static User NewUser(string uid, string? displayName) =>
        new()
        {
            FirebaseUid = uid,
            Email = $"{uid}@example.com",
            DisplayName = displayName,
            CreatedAt = new DateTimeOffset(2026, 3, 1, 12, 0, 0, TimeSpan.Zero),
        };

    private static Race NewRace(string name, int round) =>
        new()
        {
            Season = 2026,
            CircuitId = name,
            Round = round,
            Name = name,
            CircuitName = name,
            Locality = name,
            Country = name,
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
}
