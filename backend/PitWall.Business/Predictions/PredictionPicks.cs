namespace PitWall.Business.Predictions;

public record PredictionPicks(
    int PoleDriverId,
    int FirstDriverId,
    int SecondDriverId,
    int ThirdDriverId,
    int FastestLapDriverId);

public record DriverSummary(int Id, string GivenName, string FamilyName);

public enum SavePredictionStatus
{
    Saved,
    RaceNotFound,
    Locked,
    Invalid,
}

public record SavePredictionResult(SavePredictionStatus Status, IReadOnlyList<PredictionError> Errors);

public record PredictionError(string Field, string Message);
