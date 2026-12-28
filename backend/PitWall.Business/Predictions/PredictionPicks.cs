using PitWall.Data.Entities;

namespace PitWall.Business.Predictions;

public record PredictionPicks(
    int PoleDriverId,
    int FirstDriverId,
    int SecondDriverId,
    int ThirdDriverId,
    int FastestLapDriverId)
{
    public IReadOnlyList<int> Podium => [FirstDriverId, SecondDriverId, ThirdDriverId];

    public static PredictionPicks From(Prediction prediction) =>
        new(
            prediction.PoleDriverId,
            prediction.FirstDriverId,
            prediction.SecondDriverId,
            prediction.ThirdDriverId,
            prediction.FastestLapDriverId);
}

public record DriverSummary(int Id, string GivenName, string FamilyName)
{
    public static DriverSummary From(Driver driver) => new(driver.Id, driver.GivenName, driver.FamilyName);
}

public enum SavePredictionStatus
{
    Saved,
    RaceNotFound,
    Locked,
    Invalid,
}

public record SavePredictionResult(SavePredictionStatus Status, IReadOnlyList<PredictionError> Errors);

public record PredictionError(string Field, string Message);
