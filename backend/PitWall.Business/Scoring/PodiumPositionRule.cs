using PitWall.Business.Predictions;
using PitWall.Data.Entities;

namespace PitWall.Business.Scoring;

public class PodiumPositionRule : IScoringRule
{
    public ScoringRule Rule => ScoringRule.PodiumPosition;

    public int Score(PredictionPicks picks, RaceOutcome outcome) =>
        5 * picks.Podium.Zip(outcome.Podium).Count(place => place.First == place.Second);
}
