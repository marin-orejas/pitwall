using System.ComponentModel.DataAnnotations;
using System.Text.Json.Serialization;
using PitWall.Business.Predictions;
using PitWall.Data.Entities;

namespace PitWall.Api.Contracts;

public record DriverResponse(int Id, string GivenName, string FamilyName)
{
    public static DriverResponse From(DriverSummary driver) => new(driver.Id, driver.GivenName, driver.FamilyName);
}

public record PredictionRequest(
    [Required] int? PoleDriverId,
    [Required] int? FirstDriverId,
    [Required] int? SecondDriverId,
    [Required] int? ThirdDriverId,
    [Required] int? FastestLapDriverId);

public record PredictionResponse(
    int PoleDriverId,
    int FirstDriverId,
    int SecondDriverId,
    int ThirdDriverId,
    int FastestLapDriverId,
    [property: JsonIgnore(Condition = JsonIgnoreCondition.WhenWritingNull)] PredictionResultResponse? Result);

public record PredictionResultResponse(
    DriverResponse Pole,
    IReadOnlyList<DriverResponse> Podium,
    DriverResponse? FastestLap,
    int Points,
    IReadOnlyList<RuleScoreResponse> Scores);

public record RuleScoreResponse(ScoringRule Rule, int Points);
