using System.ComponentModel.DataAnnotations;
using PitWall.Business.Predictions;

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
    int FastestLapDriverId);
