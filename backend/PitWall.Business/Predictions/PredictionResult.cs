using PitWall.Data.Entities;

namespace PitWall.Business.Predictions;

public record PredictionResult(
    DriverSummary Pole,
    IReadOnlyList<DriverSummary> Podium,
    DriverSummary? FastestLap,
    int Points,
    IReadOnlyList<RuleScore> Scores);

public record RuleScore(ScoringRule Rule, int Points);
