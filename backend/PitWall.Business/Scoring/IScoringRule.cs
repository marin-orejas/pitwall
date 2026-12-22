using PitWall.Business.Predictions;
using PitWall.Data.Entities;

namespace PitWall.Business.Scoring;

public interface IScoringRule
{
    ScoringRule Rule { get; }

    int Score(PredictionPicks picks, RaceOutcome outcome);
}
