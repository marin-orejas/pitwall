using PitWall.Business.Predictions;
using PitWall.Data.Entities;

namespace PitWall.Business.Scoring;

public class PodiumDriverRule : IScoringRule
{
    public ScoringRule Rule => ScoringRule.PodiumDriver;

    public int Score(PredictionPicks picks, RaceOutcome outcome) =>
        2 * outcome.Podium.Where((driverId, place) => picks.Podium[place] != driverId && picks.Podium.Contains(driverId)).Count();
}
