using PitWall.Business.Predictions;
using PitWall.Data.Entities;

namespace PitWall.Business.Scoring;

public class FastestLapRule : IScoringRule
{
    public ScoringRule Rule => ScoringRule.FastestLap;

    public int Score(PredictionPicks picks, RaceOutcome outcome) =>
        picks.FastestLapDriverId == outcome.FastestLapDriverId ? 2 : 0;
}
