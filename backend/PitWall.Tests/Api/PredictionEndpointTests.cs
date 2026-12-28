using System.Net;
using System.Net.Http.Json;
using System.Text.Json;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.DependencyInjection;
using PitWall.Api.RateLimiting;
using PitWall.Business.Scoring;
using PitWall.Data;
using PitWall.Data.Entities;

namespace PitWall.Tests.Api;

public sealed class PredictionEndpointTests : IDisposable
{
    private static readonly Uri Drivers = new("/api/drivers", UriKind.Relative);
    private static readonly DateTimeOffset AbuDhabiQualifyingStart = new(2026, 12, 5, 14, 0, 0, TimeSpan.Zero);

    private readonly PitWallApiFactory factory = new();
    private readonly Race vegas = NewRace("vegas", 21);
    private readonly Race abuDhabi = NewRace("yas_marina", 23);
    private readonly Race cancelledRace = NewRace("imola", 7, isCancelled: true);
    private readonly Driver albon = NewDriver("Alexander", "Albon");
    private readonly Driver norris = NewDriver("Lando", "Norris");
    private readonly Driver russell = NewDriver("George", "Russell");
    private readonly Driver verstappen = NewDriver("Max", "Verstappen");
    private readonly Driver inactiveHerta = NewDriver("Colton", "Herta", isActive: false);

    public void Dispose() => factory.Dispose();

    [Fact]
    public async Task DriversReturnsActiveDriversByFamilyName()
    {
        await SeedAsync();
        using var client = ClientFor("ana");

        var body = await client.GetFromJsonAsync<JsonElement>(Drivers, TestContext.Current.CancellationToken);

        Assert.Equal(
            [
                (albon.Id, "Alexander", "Albon"),
                (norris.Id, "Lando", "Norris"),
                (russell.Id, "George", "Russell"),
                (verstappen.Id, "Max", "Verstappen"),
            ],
            body.EnumerateArray().Select(d => (
                d.GetProperty("id").GetInt32(),
                d.GetProperty("givenName").GetString(),
                d.GetProperty("familyName").GetString())));
    }

    [Fact]
    public async Task GetReturnsNoContentBeforeFirstPrediction()
    {
        await SeedAsync();
        using var client = ClientFor("ana");

        var response = await client.GetAsync(PredictionUri(vegas.Id), TestContext.Current.CancellationToken);

        Assert.Equal(HttpStatusCode.NoContent, response.StatusCode);
    }

    [Fact]
    public async Task SavedPredictionIsReturnedOnNextGet()
    {
        await SeedAsync();
        using var client = ClientFor("ana");

        var saved = await PutAsync(client, vegas.Id, ValidPrediction());

        Assert.Equal(HttpStatusCode.NoContent, saved.StatusCode);
        Assert.Equal(ValidPrediction(), await GetPredictionAsync(client));
    }

    [Fact]
    public async Task SecondPutReplacesPrediction()
    {
        await SeedAsync();
        using var client = ClientFor("ana");
        await PutAsync(client, vegas.Id, ValidPrediction());
        var changed = ValidPrediction();
        changed["poleDriverId"] = albon.Id;

        var response = await PutAsync(client, vegas.Id, changed);

        Assert.Equal(HttpStatusCode.NoContent, response.StatusCode);
        Assert.Equal(changed, await GetPredictionAsync(client));
        Assert.Single(await ReadPredictionsAsync());
    }

    [Fact]
    public async Task PredictionBelongsToUserFromTokenAndRace()
    {
        await SeedAsync();
        using var ana = ClientFor("ana");
        using var ivo = ClientFor("ivo");
        var body = ValidPrediction();
        body["userId"] = 999;

        await PutAsync(ana, vegas.Id, body);

        var users = await factory.QueryAsync(db => db.Users.AsNoTracking().ToListAsync(TestContext.Current.CancellationToken));
        var stored = Assert.Single(await ReadPredictionsAsync());
        Assert.Equal((users.Single(u => u.FirebaseUid == "ana").Id, vegas.Id), (stored.UserId, stored.RaceId));
        var response = await ivo.GetAsync(PredictionUri(vegas.Id), TestContext.Current.CancellationToken);
        Assert.Equal(HttpStatusCode.NoContent, response.StatusCode);
    }

    [Fact]
    public async Task RejectsSameDriverOnTwoPodiumPlaces()
    {
        await SeedAsync();
        using var client = ClientFor("ana");
        var body = ValidPrediction();
        body["secondDriverId"] = body["firstDriverId"];

        var response = await PutAsync(client, vegas.Id, body);

        await AssertValidationProblem(response, "SecondDriverId");
        Assert.Empty(await ReadPredictionsAsync());
    }

    [Theory]
    [InlineData("poleDriverId")]
    [InlineData("firstDriverId")]
    [InlineData("secondDriverId")]
    [InlineData("thirdDriverId")]
    [InlineData("fastestLapDriverId")]
    public async Task RejectsPredictionWithMissingField(string field)
    {
        await SeedAsync();
        using var client = ClientFor("ana");
        var body = ValidPrediction();
        body.Remove(field);

        var response = await PutAsync(client, vegas.Id, body);

        await AssertValidationProblem(response, char.ToUpperInvariant(field[0]) + field[1..]);
        Assert.Empty(await ReadPredictionsAsync());
    }

    [Fact]
    public async Task RejectsDriverWhoIsNotOnList()
    {
        await SeedAsync();
        using var client = ClientFor("ana");
        var body = ValidPrediction();
        body["fastestLapDriverId"] = inactiveHerta.Id;

        var response = await PutAsync(client, vegas.Id, body);

        await AssertValidationProblem(response, "FastestLapDriverId");
    }

    [Theory]
    [InlineData(false)]
    [InlineData(true)]
    public async Task Returns404ForUnknownOrCancelledRace(bool cancelled)
    {
        await SeedAsync();
        using var client = ClientFor("ana");
        var raceId = cancelled ? cancelledRace.Id : 999;

        var get = await client.GetAsync(PredictionUri(raceId), TestContext.Current.CancellationToken);
        var put = await PutAsync(client, raceId, ValidPrediction());

        Assert.Equal((HttpStatusCode.NotFound, HttpStatusCode.NotFound), (get.StatusCode, put.StatusCode));
    }

    [Fact]
    public async Task Returns409WhenMainQualifyingHasStarted()
    {
        await SeedAsync();
        using var client = ClientFor("ana");
        factory.Clock.SetUtcNow(AbuDhabiQualifyingStart);

        var response = await PutAsync(client, abuDhabi.Id, ValidPrediction());

        Assert.Equal(HttpStatusCode.Conflict, response.StatusCode);
        Assert.Equal("application/problem+json", response.Content.Headers.ContentType?.MediaType);
        var body = await response.Content.ReadFromJsonAsync<JsonElement>(TestContext.Current.CancellationToken);
        Assert.Equal(409, body.GetProperty("status").GetInt32());
        Assert.Empty(await ReadPredictionsAsync());
    }

    [Fact]
    public async Task PredictionSavedBeforeLockIsReturnedAfterLock()
    {
        await SeedAsync();
        using var client = ClientFor("ana");
        var saved = await PutAsync(client, abuDhabi.Id, ValidPrediction());
        Assert.Equal(HttpStatusCode.NoContent, saved.StatusCode);
        factory.Clock.SetUtcNow(AbuDhabiQualifyingStart);

        var prediction = await client.GetFromJsonAsync<Dictionary<string, int>>(
            PredictionUri(abuDhabi.Id), TestContext.Current.CancellationToken);

        Assert.Equal(ValidPrediction(), prediction);
    }

    [Fact]
    public async Task ScoredPredictionIsReturnedWithTheResultAndPointsPerRule()
    {
        await SeedAsync();
        using var client = ClientFor("ana");
        await PutAsync(client, vegas.Id, ValidPrediction());
        await AddScoredResultsAsync(fastestLap: russell);

        var body = await client.GetFromJsonAsync<JsonElement>(PredictionUri(vegas.Id), TestContext.Current.CancellationToken);

        var expected = JsonSerializer.SerializeToElement(new
        {
            poleDriverId = norris.Id,
            firstDriverId = verstappen.Id,
            secondDriverId = norris.Id,
            thirdDriverId = russell.Id,
            fastestLapDriverId = albon.Id,
            result = new
            {
                pole = DriverJson(albon),
                podium = new[] { DriverJson(verstappen), DriverJson(russell), DriverJson(norris) },
                fastestLap = DriverJson(russell),
                points = 9,
                scores = new[]
                {
                    new { rule = "Pole", points = 0 },
                    new { rule = "PodiumPosition", points = 5 },
                    new { rule = "PodiumDriver", points = 4 },
                    new { rule = "FullPodium", points = 0 },
                    new { rule = "FastestLap", points = 0 },
                },
            },
        });
        Assert.True(JsonElement.DeepEquals(expected, body), body.ToString());
    }

    [Fact]
    public async Task ResultOfRaceWithoutFastestLapHasNoFastestLapDriver()
    {
        await SeedAsync();
        using var client = ClientFor("ana");
        await PutAsync(client, vegas.Id, ValidPrediction());
        await AddScoredResultsAsync(fastestLap: null);

        var body = await client.GetFromJsonAsync<JsonElement>(PredictionUri(vegas.Id), TestContext.Current.CancellationToken);

        Assert.Equal(JsonValueKind.Null, body.GetProperty("result").GetProperty("fastestLap").ValueKind);
    }

    [Fact]
    public async Task Returns401WithoutToken()
    {
        await SeedAsync();
        using var client = factory.CreateClient();

        var drivers = await client.GetAsync(Drivers, TestContext.Current.CancellationToken);
        var get = await client.GetAsync(PredictionUri(vegas.Id), TestContext.Current.CancellationToken);
        var put = await PutAsync(client, vegas.Id, ValidPrediction());

        Assert.All([drivers, get, put], r => Assert.Equal(HttpStatusCode.Unauthorized, r.StatusCode));
    }

    [Fact]
    public async Task LimitsPredictionWritesPerUser()
    {
        await SeedAsync();
        using var ana = ClientFor("ana");
        using var ivo = ClientFor("ivo");
        for (var i = 0; i < WriteRateLimit.WritesPerMinute; i++)
        {
            Assert.Equal(HttpStatusCode.NoContent, (await PutAsync(ana, vegas.Id, ValidPrediction())).StatusCode);
        }

        var overLimit = await PutAsync(ana, vegas.Id, ValidPrediction());
        var otherUser = await PutAsync(ivo, vegas.Id, ValidPrediction());

        Assert.Equal(HttpStatusCode.TooManyRequests, overLimit.StatusCode);
        Assert.Equal("application/problem+json", overLimit.Content.Headers.ContentType?.MediaType);
        Assert.Equal(HttpStatusCode.NoContent, otherUser.StatusCode);
    }

    private Dictionary<string, int> ValidPrediction() => new()
    {
        ["poleDriverId"] = norris.Id,
        ["firstDriverId"] = verstappen.Id,
        ["secondDriverId"] = norris.Id,
        ["thirdDriverId"] = russell.Id,
        ["fastestLapDriverId"] = albon.Id,
    };

    private HttpClient ClientFor(string uid) => factory.CreateClient().Authenticate(TestAuthentication.CreateToken(uid));

    private static Uri PredictionUri(int raceId) => new($"/api/races/{raceId}/prediction", UriKind.Relative);

    private static Task<HttpResponseMessage> PutAsync(HttpClient client, int raceId, Dictionary<string, int> body) =>
        client.PutAsJsonAsync(PredictionUri(raceId), body, TestContext.Current.CancellationToken);

    private Task<Dictionary<string, int>?> GetPredictionAsync(HttpClient client) =>
        client.GetFromJsonAsync<Dictionary<string, int>>(PredictionUri(vegas.Id), TestContext.Current.CancellationToken);

    private Task<List<Prediction>> ReadPredictionsAsync() =>
        factory.QueryAsync(db => db.Predictions.AsNoTracking().ToListAsync(TestContext.Current.CancellationToken));

    private static async Task AssertValidationProblem(HttpResponseMessage response, string field)
    {
        Assert.Equal(HttpStatusCode.BadRequest, response.StatusCode);
        Assert.Equal("application/problem+json", response.Content.Headers.ContentType?.MediaType);
        var body = await response.Content.ReadFromJsonAsync<JsonElement>(TestContext.Current.CancellationToken);
        Assert.Equal([field], body.GetProperty("errors").EnumerateObject().Select(e => e.Name));
    }

    private Task<int> SeedAsync() =>
        factory.QueryAsync(db =>
        {
            abuDhabi.Sessions.Add(new Session { Type = SessionType.Qualifying, StartsAt = AbuDhabiQualifyingStart });
            db.Races.AddRange(vegas, abuDhabi, cancelledRace);
            db.Drivers.AddRange(verstappen, russell, norris, albon, inactiveHerta);
            return db.SaveChangesAsync(TestContext.Current.CancellationToken);
        });

    private async Task AddScoredResultsAsync(Driver? fastestLap)
    {
        using var scope = factory.Services.CreateScope();
        var db = scope.ServiceProvider.GetRequiredService<PitWallDbContext>();
        var race = await db.Races.SingleAsync(r => r.Id == vegas.Id, TestContext.Current.CancellationToken);
        race.PoleDriverId = albon.Id;
        race.Results = new[] { verstappen, russell, norris, albon }
            .Select((driver, index) => new RaceResult
            {
                DriverId = driver.Id,
                Position = index + 1,
                PositionText = driver == albon ? "R" : $"{index + 1}",
                Status = driver == albon ? "Retired" : "Finished",
                FastestLapRank = driver == fastestLap ? 1 : null,
            })
            .ToList();
        await db.SaveChangesAsync(TestContext.Current.CancellationToken);
        await scope.ServiceProvider.GetRequiredService<ScoringService>().ScoreAsync(TestContext.Current.CancellationToken);
    }

    private static object DriverJson(Driver driver) =>
        new { id = driver.Id, givenName = driver.GivenName, familyName = driver.FamilyName };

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
            JolpicaId = familyName,
            GivenName = givenName,
            FamilyName = familyName,
            Nationality = "Test",
            IsActive = isActive,
        };
}
