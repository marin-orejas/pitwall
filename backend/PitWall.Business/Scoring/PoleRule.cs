using PitWall.Business.Predictions;
using PitWall.Data.Entities;

namespace PitWall.Business.Scoring;

public class PoleRule : IScoringRule
{
    public ScoringRule Rule => ScoringRule.Pole;

    public int Score(PredictionPicks picks, RaceOutcome outcome) =>
        picks.PoleDriverId == outcome.PoleDriverId ? 3 : 0;
}
