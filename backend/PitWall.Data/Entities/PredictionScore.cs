namespace PitWall.Data.Entities;

public class PredictionScore
{
    public const int RuleMaxLength = 20;

    public int Id { get; set; }

    public int PredictionId { get; set; }

    public ScoringRule Rule { get; set; }

    public int Points { get; set; }
}
