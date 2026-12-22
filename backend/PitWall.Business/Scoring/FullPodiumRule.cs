using PitWall.Business.Predictions;
using PitWall.Data.Entities;

namespace PitWall.Business.Scoring;

public class FullPodiumRule : IScoringRule
{
    public ScoringRule Rule => ScoringRule.FullPodium;

    public int Score(PredictionPicks picks, RaceOutcome outcome) =>
        picks.Podium.SequenceEqual(outcome.Podium) ? 5 : 0;
}
