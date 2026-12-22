using System.Net;
using System.Net.Http.Json;
using System.Text.Json;
using PitWall.Data.Entities;

namespace PitWall.Tests.Api;

public class RacesEndpointTests
{
    private static readonly Uri Races = new("/api/races", UriKind.Relative);

    [Fact]
    public async Task ListReturnsSeasonRacesInRoundOrderWithStatusAndUtcRaceStart()
    {
        using var factory = new PitWallApiFactory();
        await SeedAsync(factory,
            NewRace("yas_marina", 22, (SessionType.Race, Utc(2026, 12, 6, 13, 0))),
            NewRace("vegas", 21, (SessionType.Qualifying, Utc(2026, 11, 21, 4, 0)), (SessionType.Race, Utc(2026, 11, 22, 4, 0))),
            NewRace("albert_park", 1, (SessionType.Race, Utc(2026, 3, 8, 4, 0))));
        using var client = AuthenticatedClient(factory);

        var response = await client.GetAsync(Races, TestContext.Current.CancellationToken);

        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
        var body = await response.Content.ReadFromJsonAsync<JsonElement>(TestContext.Current.CancellationToken);
        var races = body.EnumerateArray().ToList();
        Assert.Equal([1, 21, 22], races.Select(r => r.GetProperty("round").GetInt32()));
        Assert.Equal(["Completed", "Completed", "Upcoming"], races.Select(r => r.GetProperty("status").GetString()));
        Assert.Equal("2026-11-22T04:00:00+00:00", races[1].GetProperty("raceStartsAt").GetString());
        Assert.Equal("vegas GP", races[1].GetProperty("name").GetString());
    }

    [Fact]
    public async Task DetailReturnsSprintWeekendSessionsWithTypesAsStrings()
    {
        using var factory = new PitWallApiFactory();
        var china = NewRace("shanghai", 2,
            (SessionType.FirstPractice, Utc(2026, 3, 13, 3, 30)),
            (SessionType.SprintQualifying, Utc(2026, 3, 13, 7, 30)),
            (SessionType.Sprint, Utc(2026, 3, 14, 3, 0)),
            (SessionType.Qualifying, Utc(2026, 3, 14, 7, 0)),
            (SessionType.Race, Utc(2026, 3, 15, 7, 0)));
        await SeedAsync(factory, china);
        using var client = AuthenticatedClient(factory);

        var response = await client.GetAsync(RaceUri(china.Id), TestContext.Current.CancellationToken);

        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
        var body = await response.Content.ReadFromJsonAsync<JsonElement>(TestContext.Current.CancellationToken);
        Assert.Equal(china.Id, body.GetProperty("id").GetInt32());
        Assert.Equal("Completed", body.GetProperty("status").GetString());
        Assert.Equal(
            [
                ("FirstPractice", "2026-03-13T03:30:00+00:00"),
                ("SprintQualifying", "2026-03-13T07:30:00+00:00"),
                ("Sprint", "2026-03-14T03:00:00+00:00"),
                ("Qualifying", "2026-03-14T07:00:00+00:00"),
                ("Race", "2026-03-15T07:00:00+00:00"),
            ],
            body.GetProperty("sessions").EnumerateArray()
                .Select(s => (s.GetProperty("type").GetString(), s.GetProperty("startsAt").GetString())));
    }

    [Fact]
    public async Task DetailReturnsMainQualifyingStartAsPredictionLockTime()
    {
        using var factory = new PitWallApiFactory();
        var china = NewRace("shanghai", 2,
            (SessionType.SprintQualifying, Utc(2026, 3, 13, 7, 30)),
            (SessionType.Qualifying, Utc(2026, 3, 14, 7, 0)),
            (SessionType.Race, Utc(2026, 3, 15, 7, 0)));
        await SeedAsync(factory, china);
        using var client = AuthenticatedClient(factory);

        var body = await client.GetFromJsonAsync<JsonElement>(RaceUri(china.Id), TestContext.Current.CancellationToken);

        Assert.Equal("2026-03-14T07:00:00+00:00", body.GetProperty("predictionLocksAt").GetString());
    }

    [Fact]
    public async Task DetailTellsWhetherTheRaceHasResults()
    {
        using var factory = new PitWallApiFactory();
        var vegas = NewRace("vegas", 21);
        vegas.PoleDriver = new Driver
        {
            JolpicaId = "norris",
            GivenName = "Lando",
            FamilyName = "Norris",
            Nationality = "British",
        };
        var qatar = NewRace("losail", 22);
        await SeedAsync(factory, vegas, qatar);
        using var client = AuthenticatedClient(factory);

        var withResults = await client.GetFromJsonAsync<JsonElement>(RaceUri(vegas.Id), TestContext.Current.CancellationToken);
        var without = await client.GetFromJsonAsync<JsonElement>(RaceUri(qatar.Id), TestContext.Current.CancellationToken);

        Assert.Equal(
            (true, false), (withResults.GetProperty("hasResults").GetBoolean(), without.GetProperty("hasResults").GetBoolean()));
    }

    [Fact]
    public async Task DetailReturns404ProblemForUnknownRace()
    {
        using var factory = new PitWallApiFactory();
        using var client = AuthenticatedClient(factory);

        var response = await client.GetAsync(RaceUri(999), TestContext.Current.CancellationToken);

        await AssertNotFoundProblem(response);
    }

    [Fact]
    public async Task ListOmitsCancelledRace()
    {
        using var factory = new PitWallApiFactory();
        await SeedAsync(factory,
            NewRace("albert_park", 1, (SessionType.Race, Utc(2026, 3, 8, 4, 0))),
            Cancelled(NewRace("shanghai", 2, (SessionType.Race, Utc(2026, 3, 15, 7, 0)))));
        using var client = AuthenticatedClient(factory);

        var body = await client.GetFromJsonAsync<JsonElement>(Races, TestContext.Current.CancellationToken);

        Assert.Equal(["albert_park GP"], body.EnumerateArray().Select(r => r.GetProperty("name").GetString()));
    }

    [Fact]
    public async Task DetailReturns404ProblemForCancelledRace()
    {
        using var factory = new PitWallApiFactory();
        var china = Cancelled(NewRace("shanghai", 2, (SessionType.Race, Utc(2026, 3, 15, 7, 0))));
        await SeedAsync(factory, china);
        using var client = AuthenticatedClient(factory);

        var response = await client.GetAsync(RaceUri(china.Id), TestContext.Current.CancellationToken);

        await AssertNotFoundProblem(response);
    }

    [Theory]
    [InlineData("/api/races")]
    [InlineData("/api/races/1")]
    public async Task Returns401WithoutToken(string path)
    {
        using var factory = new PitWallApiFactory();
        await SeedAsync(factory, NewRace("albert_park", 1, (SessionType.Race, Utc(2026, 3, 8, 4, 0))));
        using var client = factory.CreateClient();

        var response = await client.GetAsync(new Uri(path, UriKind.Relative), TestContext.Current.CancellationToken);

        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }

    private static HttpClient AuthenticatedClient(PitWallApiFactory factory) =>
        factory.CreateClient().Authenticate(TestAuthentication.CreateToken("firebase-uid-1"));

    private static Uri RaceUri(int id) => new($"/api/races/{id}", UriKind.Relative);

    private static async Task AssertNotFoundProblem(HttpResponseMessage response)
    {
        Assert.Equal(HttpStatusCode.NotFound, response.StatusCode);
        Assert.Equal("application/problem+json", response.Content.Headers.ContentType?.MediaType);
        var body = await response.Content.ReadFromJsonAsync<JsonElement>(TestContext.Current.CancellationToken);
        Assert.Equal(404, body.GetProperty("status").GetInt32());
    }

    private static Task<int> SeedAsync(PitWallApiFactory factory, params Race[] races) =>
        factory.QueryAsync(db =>
        {
            db.Races.AddRange(races);
            return db.SaveChangesAsync(TestContext.Current.CancellationToken);
        });

    private static Race NewRace(string circuitId, int round, params (SessionType Type, DateTimeOffset StartsAt)[] sessions) =>
        new()
        {
            Season = 2026,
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
