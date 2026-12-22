using Microsoft.EntityFrameworkCore;
using PitWall.Data.Entities;

namespace PitWall.Data.Predictions;

public class ScoreRepository(PitWallDbContext db)
{
    public Task<List<Prediction>> GetUnscoredPredictionsAsync(CancellationToken cancellationToken) =>
        db.Predictions.AsNoTrackingWithIdentityResolution()
            .Include(p => p.Race!).ThenInclude(r => r.Results)
            .Where(p => p.Race!.PoleDriverId != null && !p.Scores.Any())
            .ToListAsync(cancellationToken);

    public Task AddAsync(IEnumerable<PredictionScore> scores, CancellationToken cancellationToken)
    {
        db.PredictionScores.AddRange(scores);
        return db.SaveChangesAsync(cancellationToken);
    }
}
