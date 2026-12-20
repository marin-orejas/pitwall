using System.Globalization;
using System.Net.Http.Json;
using System.Text.Json;
using Microsoft.Extensions.Options;
using PitWall.Data.Entities;
using PitWall.Data.Races;

namespace PitWall.Data.Jolpica;

public class JolpicaRaceDataProvider(HttpClient httpClient, IOptions<JolpicaOptions> options) : IRaceDataProvider
{
    public static readonly Uri BaseAddress = new("https://api.jolpi.ca/ergast/f1/");

    private const int PageLimit = 100;

    private string Season => options.Value.Season?.ToString(CultureInfo.InvariantCulture) ?? "current";

    public async Task<IReadOnlyList<ScheduledRace>> GetRacesAsync(CancellationToken cancellationToken)
    {
        var data = await GetAsync($"{Season}/races", cancellationToken);
        var races = data.RaceTable?.Races ?? throw Invalid("RaceTable.Races");
        return races.Select(race => ToScheduledRace(race ?? throw Invalid("Races"))).ToList();
    }

    public async Task<IReadOnlyList<SeasonDriver>> GetDriversAsync(CancellationToken cancellationToken)
    {
        var data = await GetAsync($"{Season}/driverstandings", cancellationToken);
        var lists = data.StandingsTable?.StandingsLists ?? throw Invalid("StandingsTable.StandingsLists");
        return lists
            .SelectMany(list => list?.DriverStandings ?? throw Invalid("DriverStandings"))
            .Select(standing => ToSeasonDriver(standing?.Driver ?? throw Invalid("DriverStandings.Driver")))
            .ToList();
    }

    public async Task<PublishedResults?> GetResultsAsync(int season, int round, string circuitId, CancellationToken cancellationToken)
    {
        var race = await GetRaceAsync($"{season}/{round}/results", circuitId, cancellationToken);
        if (race is null)
        {
            return null;
        }

        var results = race.Results ?? throw Invalid("Results");
        if (results.Count == 0)
        {
            return null;
        }

        var drivers = results.Select(result => ToDriverResult(result ?? throw Invalid("Results"))).ToList();
        var qualifying = await GetRaceAsync($"{season}/{round}/qualifying", circuitId, cancellationToken);
        return qualifying is null ? null : new PublishedResults(ToPoleDriver(qualifying), drivers);
    }

    private async Task<RaceDto?> GetRaceAsync(string path, string circuitId, CancellationToken cancellationToken)
    {
        var data = await GetAsync(path, cancellationToken);
        var races = data.RaceTable?.Races ?? throw Invalid("RaceTable.Races");
        if (races.Count == 0)
        {
            return null;
        }

        return races[0]?.Circuit?.CircuitId == circuitId ? races[0] : throw Invalid("Circuit.circuitId");
    }

    private async Task<MRDataDto> GetAsync(string path, CancellationToken cancellationToken)
    {
        var uri = new Uri($"{path}/?limit={PageLimit}", UriKind.Relative);
        using var response = await httpClient.GetAsync(uri, cancellationToken);
        response.EnsureSuccessStatusCode();
        try
        {
            var body = await response.Content.ReadFromJsonAsync<ResponseDto>(JsonSerializerOptions.Web, cancellationToken);
            var data = body?.MRData ?? throw Invalid("MRData");
            return ParseNumber(data.Total, "total") <= PageLimit ? data : throw Invalid("total");
        }
        catch (JsonException exception)
        {
            throw new InvalidDataException("Jolpica returned a response that is not valid JSON.", exception);
        }
    }

    private static ScheduledRace ToScheduledRace(RaceDto race)
    {
        var sessions = new List<ScheduledSession>();
        AddSession(sessions, SessionType.FirstPractice, race.FirstPractice);
        AddSession(sessions, SessionType.SecondPractice, race.SecondPractice);
        AddSession(sessions, SessionType.ThirdPractice, race.ThirdPractice);
        AddSession(sessions, SessionType.SprintQualifying, race.SprintQualifying);
        AddSession(sessions, SessionType.Sprint, race.Sprint);
        AddSession(sessions, SessionType.Qualifying, race.Qualifying);
        AddSession(sessions, SessionType.Race, new SessionDto(Required(race.Date, "date", 10), race.Time));

        return new ScheduledRace(
            ParseNumber(race.Season, "season"),
            Required(race.Circuit?.CircuitId, "Circuit.circuitId", Race.CircuitIdMaxLength),
            ParseNumber(race.Round, "round"),
            Required(race.RaceName, "raceName", Race.NameMaxLength),
            Required(race.Circuit?.CircuitName, "Circuit.circuitName", Race.NameMaxLength),
            Required(race.Circuit?.Location?.Locality, "Circuit.Location.locality", Race.NameMaxLength),
            Required(race.Circuit?.Location?.Country, "Circuit.Location.country", Race.NameMaxLength),
            sessions);
    }

    private static void AddSession(List<ScheduledSession> sessions, SessionType type, SessionDto? session)
    {
        if (session?.Time is null)
        {
            return;
        }

        if (!DateTimeOffset.TryParseExact(
                $"{session.Date}T{session.Time}",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                CultureInfo.InvariantCulture,
                DateTimeStyles.AssumeUniversal,
                out var startsAt))
        {
            throw Invalid($"{type}.date");
        }

        sessions.Add(new ScheduledSession(type, startsAt));
    }

    private static DriverResult ToDriverResult(ResultDto result) =>
        new(
            ToSeasonDriver(result.Driver ?? throw Invalid("Results.Driver")),
            ParseNumber(result.Position, "position"),
            Required(result.PositionText, "positionText", RaceResult.PositionTextMaxLength),
            Required(result.Status, "status", RaceResult.StatusMaxLength),
            result.FastestLap?.Rank is null ? null : ParseNumber(result.FastestLap.Rank, "FastestLap.rank"));

    private static SeasonDriver ToPoleDriver(RaceDto race)
    {
        var results = race.QualifyingResults ?? throw Invalid("QualifyingResults");
        return ToSeasonDriver(results.Find(result => result?.Position == "1")?.Driver ?? throw Invalid("QualifyingResults.Driver"));
    }

    private static SeasonDriver ToSeasonDriver(DriverDto driver) =>
        new(
            Required(driver.DriverId, "driverId", Driver.JolpicaIdMaxLength),
            driver.PermanentNumber is null ? null : ParseNumber(driver.PermanentNumber, "permanentNumber"),
            driver.Code is null ? null : Required(driver.Code, "code", Driver.CodeMaxLength),
            Required(driver.GivenName, "givenName", Driver.NameMaxLength),
            Required(driver.FamilyName, "familyName", Driver.NameMaxLength),
            Required(driver.Nationality, "nationality", Driver.NameMaxLength));

    private static int ParseNumber(string? value, string field) =>
        int.TryParse(value, NumberStyles.None, CultureInfo.InvariantCulture, out var number)
            ? number
            : throw Invalid(field);

    private static string Required(string? value, string field, int maxLength) =>
        string.IsNullOrWhiteSpace(value) || value.Length > maxLength ? throw Invalid(field) : value;

    private static InvalidDataException Invalid(string field) =>
        new($"Jolpica response has a missing or invalid '{field}'.");

    private sealed record ResponseDto(MRDataDto? MRData);

    private sealed record MRDataDto(string? Total, RaceTableDto? RaceTable, StandingsTableDto? StandingsTable);

    private sealed record RaceTableDto(List<RaceDto?>? Races);

    private sealed record RaceDto(
        string? Season,
        string? Round,
        string? RaceName,
        CircuitDto? Circuit,
        string? Date,
        string? Time,
        SessionDto? FirstPractice,
        SessionDto? SecondPractice,
        SessionDto? ThirdPractice,
        SessionDto? SprintQualifying,
        SessionDto? Sprint,
        SessionDto? Qualifying,
        List<ResultDto?>? QualifyingResults,
        List<ResultDto?>? Results);

    private sealed record ResultDto(
        string? Position,
        string? PositionText,
        string? Status,
        DriverDto? Driver,
        FastestLapDto? FastestLap);

    private sealed record FastestLapDto(string? Rank);

    private sealed record CircuitDto(string? CircuitId, string? CircuitName, LocationDto? Location);

    private sealed record LocationDto(string? Locality, string? Country);

    private sealed record SessionDto(string? Date, string? Time);

    private sealed record StandingsTableDto(List<StandingsListDto?>? StandingsLists);

    private sealed record StandingsListDto(List<DriverStandingDto?>? DriverStandings);

    private sealed record DriverStandingDto(DriverDto? Driver);

    private sealed record DriverDto(
        string? DriverId,
        string? PermanentNumber,
        string? Code,
        string? GivenName,
        string? FamilyName,
        string? Nationality);
}
