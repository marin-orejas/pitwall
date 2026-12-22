using Microsoft.EntityFrameworkCore;
using PitWall.Data.Entities;

namespace PitWall.Data.Predictions;

public class PredictionRepository(PitWallDbContext db)
{
    public Task<Prediction?> FindAsync(int userId, int raceId, CancellationToken cancellationToken) =>
        db.Predictions.AsNoTracking()
            .SingleOrDefaultAsync(p => p.UserId == userId && p.RaceId == raceId, cancellationToken);

    public Task<Prediction?> FindScoredAsync(int userId, int raceId, CancellationToken cancellationToken) =>
        db.Predictions.AsNoTracking()
            .Include(p => p.Scores)
            .Include(p => p.Race!).ThenInclude(r => r.PoleDriver)
            .Include(p => p.Race!).ThenInclude(r => r.Results).ThenInclude(r => r.Driver)
            .SingleOrDefaultAsync(p => p.UserId == userId && p.RaceId == raceId && p.Scores.Any(), cancellationToken);

    public Task<List<Prediction>> GetForRaceAsync(
        int raceId,
        IReadOnlyCollection<int> userIds,
        CancellationToken cancellationToken) =>
        db.Predictions.AsNoTracking()
            .Where(p => p.RaceId == raceId && userIds.Contains(p.UserId))
            .ToListAsync(cancellationToken);

    public async Task SaveAsync(Prediction prediction, CancellationToken cancellationToken)
    {
        var existing = await db.Predictions
            .SingleOrDefaultAsync(p => p.UserId == prediction.UserId && p.RaceId == prediction.RaceId, cancellationToken);
        if (existing is null)
        {
            db.Predictions.Add(prediction);
        }
        else
        {
            prediction.Id = existing.Id;
            db.Entry(existing).CurrentValues.SetValues(prediction);
        }

        await db.SaveChangesAsync(cancellationToken);
    }
}
