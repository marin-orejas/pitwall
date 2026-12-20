using System.ComponentModel.DataAnnotations;

namespace PitWall.Api.Contracts;

public record DriverResponse(int Id, string GivenName, string FamilyName);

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
