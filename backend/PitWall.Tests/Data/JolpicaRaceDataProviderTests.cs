using System.Net;
using System.Web;
using Microsoft.Extensions.Options;
using PitWall.Data.Entities;
using PitWall.Data.Jolpica;
using PitWall.Data.Races;

namespace PitWall.Tests.Data;

public class JolpicaRaceDataProviderTests
{
    private const string RacesPath = "/ergast/f1/2026/races/";
    private const string DriversPath = "/ergast/f1/2026/driverstandings/";

    [Fact]
    public async Task ParsesNormalWeekendWithFiveSessions()
    {
        using var handler = new StubJolpicaHandler().Respond(RacesPath, Fixture("jolpica-races-2026.json"));
        var provider = Provider(handler, 2026);

        var races = await provider.GetRacesAsync(TestContext.Current.CancellationToken);

        var race = races.Single(r => r.Round == 1);
        Assert.Equal(2026, race.Season);
        Assert.Equal("albert_park", race.CircuitId);
        Assert.Equal("Australian Grand Prix", race.Name);
        Assert.Equal("Albert Park Grand Prix Circuit", race.CircuitName);
        Assert.Equal("Melbourne", race.Locality);
        Assert.Equal("Australia", race.Country);
        Assert.Equal(
            [
                new ScheduledSession(SessionType.FirstPractice, Utc(2026, 3, 6, 1, 30)),
                new ScheduledSession(SessionType.SecondPractice, Utc(2026, 3, 6, 5, 0)),
                new ScheduledSession(SessionType.ThirdPractice, Utc(2026, 3, 7, 1, 30)),
                new ScheduledSession(SessionType.Qualifying, Utc(2026, 3, 7, 5, 0)),
                new ScheduledSession(SessionType.Race, Utc(2026, 3, 8, 4, 0)),
            ],
            race.Sessions.OrderBy(s => s.StartsAt));
        Assert.All(race.Sessions, s => Assert.Equal(TimeSpan.Zero, s.StartsAt.Offset));
    }

    [Fact]
    public async Task ParsesSprintWeekendWithSprintSessionsAndMainQualifying()
    {
        using var handler = new StubJolpicaHandler().Respond(RacesPath, Fixture("jolpica-races-2026.json"));
        var provider = Provider(handler, 2026);

        var races = await provider.GetRacesAsync(TestContext.Current.CancellationToken);

        var race = races.Single(r => r.Round == 2);
        Assert.Equal(
            [
                new ScheduledSession(SessionType.FirstPractice, Utc(2026, 3, 13, 3, 30)),
                new ScheduledSession(SessionType.SprintQualifying, Utc(2026, 3, 13, 7, 30)),
                new ScheduledSession(SessionType.Sprint, Utc(2026, 3, 14, 3, 0)),
                new ScheduledSession(SessionType.Qualifying, Utc(2026, 3, 14, 7, 0)),
                new ScheduledSession(SessionType.Race, Utc(2026, 3, 15, 7, 0)),
            ],
            race.Sessions.OrderBy(s => s.StartsAt));
        Assert.All(race.Sessions, s => Assert.Equal(TimeSpan.Zero, s.StartsAt.Offset));
    }

    [Fact]
    public async Task StoresLasVegasRaceStartInUtcAlthoughLocalDayDiffers()
    {
        using var handler = new StubJolpicaHandler().Respond(RacesPath, Fixture("jolpica-races-2026.json"));
        var provider = Provider(handler, 2026);

        var races = await provider.GetRacesAsync(TestContext.Current.CancellationToken);

        var race = races.Single(r => r.Round == 21);
        var raceStart = race.Sessions.Single(s => s.Type == SessionType.Race).StartsAt;
        var qualifyingStart = race.Sessions.Single(s => s.Type == SessionType.Qualifying).StartsAt;
        Assert.Equal(DateTimeOffset.Parse("2026-11-22T04:00:00+00:00", System.Globalization.CultureInfo.InvariantCulture), raceStart);
        Assert.Equal(TimeSpan.Zero, raceStart.Offset);
        Assert.Equal(Utc(2026, 11, 21, 4, 0), qualifyingStart);
        Assert.Equal(TimeSpan.Zero, qualifyingStart.Offset);
        Assert.Equal(DayOfWeek.Saturday, TimeZoneInfo.ConvertTime(raceStart, TimeZoneInfo.FindSystemTimeZoneById("America/Los_Angeles")).DayOfWeek);
        Assert.Equal(DayOfWeek.Sunday, TimeZoneInfo.ConvertTime(raceStart, TimeZoneInfo.FindSystemTimeZoneById("Europe/Zagreb")).DayOfWeek);
    }

    [Fact]
    public async Task ReturnsAllRacesInResponseOrder()
    {
        using var handler = new StubJolpicaHandler().Respond(RacesPath, Fixture("jolpica-races-2026.json"));
        var provider = Provider(handler, 2026);

        var races = await provider.GetRacesAsync(TestContext.Current.CancellationToken);

        Assert.Equal([1, 2, 21], races.Select(r => r.Round));
        Assert.Equal(["Australian Grand Prix", "Chinese Grand Prix", "Las Vegas Grand Prix"], races.Select(r => r.Name));
    }

    [Fact]
    public async Task ParsesEveryDriverFromStandings()
    {
        using var handler = new StubJolpicaHandler().Respond(DriversPath, Fixture("jolpica-driverstandings-2026.json"));
        var provider = Provider(handler, 2026);

        var drivers = await provider.GetDriversAsync(TestContext.Current.CancellationToken);

        Assert.Equal(
            [
                new SeasonDriver("albon", 23, "ALB", "Alexander", "Albon", "Thai"),
                new SeasonDriver("max_verstappen", 3, "VER", "Max", "Verstappen", "Dutch"),
                new SeasonDriver("norris", 1, "NOR", "Lando", "Norris", "British"),
                new SeasonDriver("rafael_camara", 51, "CAM", "Rafael", "Camara", "Brazilian"),
            ],
            drivers.OrderBy(d => d.JolpicaId, StringComparer.Ordinal));
    }

    [Fact]
    public async Task ParsesDriverWithoutPermanentNumber()
    {
        const string driver = """{"driverId":"colton_herta","code":"HER","givenName":"Colton","familyName":"Herta","nationality":"American"}""";
        using var handler = new StubJolpicaHandler().Respond(DriversPath, DriversResponse(driver));
        var provider = Provider(handler, 2026);

        var drivers = await provider.GetDriversAsync(TestContext.Current.CancellationToken);

        Assert.Equal([new SeasonDriver("colton_herta", null, "HER", "Colton", "Herta", "American")], drivers);
    }

    [Fact]
    public async Task ReturnsNoDriversBeforeFirstRaceOfSeason()
    {
        const string response = """{"MRData":{"series":"f1","limit":"100","offset":"0","total":"0","StandingsTable":{"season":"2027","round":null,"StandingsLists":[]}}}""";
        using var handler = new StubJolpicaHandler().Respond("/ergast/f1/2027/driverstandings/", response);
        var provider = Provider(handler, 2027);

        var drivers = await provider.GetDriversAsync(TestContext.Current.CancellationToken);

        Assert.Empty(drivers);
    }

    [Fact]
    public async Task RequestsRacesOfConfiguredSeasonWithLimit100()
    {
        using var handler = new StubJolpicaHandler().Respond(RacesPath, Fixture("jolpica-races-2026.json"));
        var provider = Provider(handler, 2026);

        await provider.GetRacesAsync(TestContext.Current.CancellationToken);

        var request = Assert.Single(handler.Requests);
        Assert.Equal(RacesPath, request.AbsolutePath);
        Assert.Equal("100", HttpUtility.ParseQueryString(request.Query)["limit"]);
    }

    [Fact]
    public async Task RequestsDriversOfConfiguredSeasonWithLimit100()
    {
        using var handler = new StubJolpicaHandler().Respond(DriversPath, Fixture("jolpica-driverstandings-2026.json"));
        var provider = Provider(handler, 2026);

        await provider.GetDriversAsync(TestContext.Current.CancellationToken);

        var request = Assert.Single(handler.Requests);
        Assert.Equal(DriversPath, request.AbsolutePath);
        Assert.Equal("100", HttpUtility.ParseQueryString(request.Query)["limit"]);
    }

    [Fact]
    public async Task RequestsCurrentSeasonWhenSeasonIsNotConfigured()
    {
        using var handler = new StubJolpicaHandler().Respond("/ergast/f1/current/races/", Fixture("jolpica-races-2026.json"));
        var provider = Provider(handler, null);

        await provider.GetRacesAsync(TestContext.Current.CancellationToken);

        var request = Assert.Single(handler.Requests);
        Assert.Equal("/ergast/f1/current/races/", request.AbsolutePath);
    }

    [Theory]
    [InlineData(HttpStatusCode.TooManyRequests)]
    [InlineData(HttpStatusCode.InternalServerError)]
    public async Task ThrowsHttpRequestExceptionWhenJolpicaReturnsError(HttpStatusCode status)
    {
        using var handler = new StubJolpicaHandler().Respond(RacesPath, status, "{}");
        var provider = Provider(handler, 2026);

        await Assert.ThrowsAsync<HttpRequestException>(() => provider.GetRacesAsync(TestContext.Current.CancellationToken));
    }

    [Fact]
    public async Task RejectsRaceWithNonNumericRound()
    {
        const string race = """{"season":"2026","round":"x","raceName":"Test Grand Prix","Circuit":{"circuitId":"test","circuitName":"Test Circuit","Location":{"locality":"Town","country":"Land"}},"date":"2026-05-10","time":"13:00:00Z","Qualifying":{"date":"2026-05-09","time":"14:00:00Z"}}""";
        using var handler = new StubJolpicaHandler().Respond(RacesPath, RacesResponse(race));
        var provider = Provider(handler, 2026);

        await Assert.ThrowsAsync<InvalidDataException>(() => provider.GetRacesAsync(TestContext.Current.CancellationToken));
    }

    [Fact]
    public async Task RejectsRaceWithoutName()
    {
        const string race = """{"season":"2026","round":"5","Circuit":{"circuitId":"test","circuitName":"Test Circuit","Location":{"locality":"Town","country":"Land"}},"date":"2026-05-10","time":"13:00:00Z","Qualifying":{"date":"2026-05-09","time":"14:00:00Z"}}""";
        using var handler = new StubJolpicaHandler().Respond(RacesPath, RacesResponse(race));
        var provider = Provider(handler, 2026);

        await Assert.ThrowsAsync<InvalidDataException>(() => provider.GetRacesAsync(TestContext.Current.CancellationToken));
    }

    [Fact]
    public async Task RejectsRaceWithoutCircuitId()
    {
        const string race = """{"season":"2026","round":"5","raceName":"Test Grand Prix","Circuit":{"circuitName":"Test Circuit","Location":{"locality":"Town","country":"Land"}},"date":"2026-05-10","time":"13:00:00Z","Qualifying":{"date":"2026-05-09","time":"14:00:00Z"}}""";
        using var handler = new StubJolpicaHandler().Respond(RacesPath, RacesResponse(race));
        var provider = Provider(handler, 2026);

        await Assert.ThrowsAsync<InvalidDataException>(() => provider.GetRacesAsync(TestContext.Current.CancellationToken));
    }

    [Theory]
    [InlineData("101")]
    [InlineData("")]
    public async Task RejectsResponseWithMoreRecordsThanLimitOrWithoutTotal(string total)
    {
        var response = """{"MRData":{"series":"f1","limit":"100","offset":"0","total":"TOTAL","StandingsTable":{"season":"2026","round":null,"StandingsLists":[]}}}"""
            .Replace("TOTAL", total, StringComparison.Ordinal);
        using var handler = new StubJolpicaHandler().Respond(DriversPath, response);
        var provider = Provider(handler, 2026);

        await Assert.ThrowsAsync<InvalidDataException>(() => provider.GetDriversAsync(TestContext.Current.CancellationToken));
    }

    [Fact]
    public async Task RejectsResponseWithoutMRData()
    {
        using var handler = new StubJolpicaHandler().Respond(RacesPath, """{"RaceTable":{"season":"2026","Races":[]}}""");
        var provider = Provider(handler, 2026);

        await Assert.ThrowsAsync<InvalidDataException>(() => provider.GetRacesAsync(TestContext.Current.CancellationToken));
    }

    [Fact]
    public async Task RejectsSessionWithUnparsableDate()
    {
        const string race = """{"season":"2026","round":"5","raceName":"Test Grand Prix","Circuit":{"circuitId":"test","circuitName":"Test Circuit","Location":{"locality":"Town","country":"Land"}},"date":"2026-05-10","time":"13:00:00Z","Qualifying":{"date":"not-a-date","time":"14:00:00Z"}}""";
        using var handler = new StubJolpicaHandler().Respond(RacesPath, RacesResponse(race));
        var provider = Provider(handler, 2026);

        await Assert.ThrowsAsync<InvalidDataException>(() => provider.GetRacesAsync(TestContext.Current.CancellationToken));
    }

    [Fact]
    public async Task SkipsSessionWithoutTimeAndKeepsOtherSessions()
    {
        const string race = """{"season":"2026","round":"5","raceName":"Test Grand Prix","Circuit":{"circuitId":"test","circuitName":"Test Circuit","Location":{"locality":"Town","country":"Land"}},"date":"2026-05-10","time":"13:00:00Z","FirstPractice":{"date":"2026-05-08"},"Qualifying":{"date":"2026-05-09","time":"14:00:00Z"}}""";
        using var handler = new StubJolpicaHandler().Respond(RacesPath, RacesResponse(race));
        var provider = Provider(handler, 2026);

        var races = await provider.GetRacesAsync(TestContext.Current.CancellationToken);

        Assert.Equal(
            [
                new ScheduledSession(SessionType.Qualifying, Utc(2026, 5, 9, 14, 0)),
                new ScheduledSession(SessionType.Race, Utc(2026, 5, 10, 13, 0)),
            ],
            Assert.Single(races).Sessions.OrderBy(s => s.StartsAt));
    }

    [Fact]
    public async Task OmitsRaceSessionWhenRaceTimeIsMissing()
    {
        const string race = """{"season":"2026","round":"5","raceName":"Test Grand Prix","Circuit":{"circuitId":"test","circuitName":"Test Circuit","Location":{"locality":"Town","country":"Land"}},"date":"2026-05-10","Qualifying":{"date":"2026-05-09","time":"14:00:00Z"}}""";
        using var handler = new StubJolpicaHandler().Respond(RacesPath, RacesResponse(race));
        var provider = Provider(handler, 2026);

        var races = await provider.GetRacesAsync(TestContext.Current.CancellationToken);

        var parsed = Assert.Single(races);
        Assert.Equal(5, parsed.Round);
        Assert.Equal([new ScheduledSession(SessionType.Qualifying, Utc(2026, 5, 9, 14, 0))], parsed.Sessions);
    }

    [Fact]
    public async Task RejectsDriverWithoutDriverId()
    {
        const string driver = """{"permanentNumber":"23","code":"ALB","givenName":"Alexander","familyName":"Albon","nationality":"Thai"}""";
        using var handler = new StubJolpicaHandler().Respond(DriversPath, DriversResponse(driver));
        var provider = Provider(handler, 2026);

        await Assert.ThrowsAsync<InvalidDataException>(() => provider.GetDriversAsync(TestContext.Current.CancellationToken));
    }

    [Fact]
    public async Task RejectsDriverWithoutFamilyName()
    {
        const string driver = """{"driverId":"albon","permanentNumber":"23","code":"ALB","givenName":"Alexander","nationality":"Thai"}""";
        using var handler = new StubJolpicaHandler().Respond(DriversPath, DriversResponse(driver));
        var provider = Provider(handler, 2026);

        await Assert.ThrowsAsync<InvalidDataException>(() => provider.GetDriversAsync(TestContext.Current.CancellationToken));
    }

    [Theory]
    [InlineData("""{"MRData":{"total":"1"}}""")]
    [InlineData("""{"MRData":{"total":"1","StandingsTable":{"season":"2026","round":"23"}}}""")]
    [InlineData("""{"MRData":{"total":"1","StandingsTable":{"season":"2026","round":"23","StandingsLists":[{"season":"2026","round":"23"}]}}}""")]
    [InlineData("""{"MRData":{"total":"1","StandingsTable":{"season":"2026","round":"23","StandingsLists":[{"season":"2026","round":"23","DriverStandings":[{"position":"1"}]}]}}}""")]
    public async Task RejectsStandingsWithMissingPart(string response)
    {
        using var handler = new StubJolpicaHandler().Respond(DriversPath, response);
        var provider = Provider(handler, 2026);

        await Assert.ThrowsAsync<InvalidDataException>(() => provider.GetDriversAsync(TestContext.Current.CancellationToken));
    }

    private static JolpicaRaceDataProvider Provider(StubJolpicaHandler handler, int? season) =>
        new(
            new HttpClient(handler, disposeHandler: false) { BaseAddress = JolpicaRaceDataProvider.BaseAddress },
            Options.Create(new JolpicaOptions { Season = season }));

    private static string Fixture(string name) =>
        File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "fixtures", name));

    private static string RacesResponse(string race) =>
        """{"MRData":{"series":"f1","limit":"100","offset":"0","total":"1","RaceTable":{"season":"2026","Races":[""" + race + "]}}}";

    private static string DriversResponse(string driver) =>
        """{"MRData":{"series":"f1","limit":"100","offset":"0","total":"1","StandingsTable":{"season":"2026","round":"23","StandingsLists":[{"season":"2026","round":"23","DriverStandings":[{"position":"1","points":"0","Driver":""" + driver + "}]}]}}}";

    private static DateTimeOffset Utc(int year, int month, int day, int hour, int minute) =>
        new(year, month, day, hour, minute, 0, TimeSpan.Zero);
}
