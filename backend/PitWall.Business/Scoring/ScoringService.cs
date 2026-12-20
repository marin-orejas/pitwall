using Microsoft.Extensions.Logging;
using PitWall.Business.Predictions;
using PitWall.Data.Entities;
using PitWall.Data.Predictions;

namespace PitWall.Business.Scoring;

public partial class ScoringService(
    ScoreRepository scores,
    IEnumerable<IScoringRule> rules,
    ILogger<ScoringService> logger)
{
    public async Task ScoreAsync(CancellationToken cancellationToken)
    {
        var predictions = await scores.GetUnscoredPredictionsAsync(cancellationToken);
        if (predictions.Count == 0)
        {
            return;
        }

        await scores.AddAsync(predictions.SelectMany(Score), cancellationToken);
        LogScored(logger, predictions.Count);
    }

    private IEnumerable<PredictionScore> Score(Prediction prediction)
    {
        var picks = PredictionPicks.From(prediction);
        var outcome = RaceOutcome.From(prediction.Race!);
        return rules.Select(rule => new PredictionScore
        {
            PredictionId = prediction.Id,
            Rule = rule.Rule,
            Points = rule.Score(picks, outcome),
        });
    }

    [LoggerMessage(Level = LogLevel.Information, Message = "Scored {PredictionCount} predictions")]
    private static partial void LogScored(ILogger logger, int predictionCount);
}
