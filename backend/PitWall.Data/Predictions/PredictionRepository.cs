using Microsoft.EntityFrameworkCore;
using PitWall.Data.Entities;

namespace PitWall.Data.Predictions;

public class PredictionRepository(PitWallDbContext db)
{
    public Task<Prediction?> FindAsync(int userId, int raceId, CancellationToken cancellationToken) =>
        db.Predictions.AsNoTracking()
            .SingleOrDefaultAsync(p => p.UserId == userId && p.RaceId == raceId, cancellationToken);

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
