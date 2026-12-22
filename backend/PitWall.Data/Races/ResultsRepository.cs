using Microsoft.EntityFrameworkCore;
using PitWall.Data.Entities;

namespace PitWall.Data.Races;

public class ResultsRepository(PitWallDbContext db)
{
    public Task<List<Race>> GetRacesWithoutResultsAsync(CancellationToken cancellationToken) =>
        db.Races.AsNoTracking()
            .Include(r => r.Sessions)
            .Where(r => !r.IsCancelled && r.PoleDriverId == null)
            .ToListAsync(cancellationToken);

    public async Task SaveAsync(int raceId, PublishedResults results, CancellationToken cancellationToken)
    {
        var race = await db.Races.Include(r => r.Results).SingleAsync(r => r.Id == raceId, cancellationToken);
        var drivers = await db.Drivers.ToDictionaryAsync(d => d.JolpicaId, cancellationToken);
        foreach (var published in results.Drivers.Select(r => r.Driver).Append(results.PoleDriver))
        {
            if (!drivers.ContainsKey(published.JolpicaId))
            {
                drivers.Add(published.JolpicaId, published.ToDriver());
            }
        }

        race.PoleDriver = drivers[results.PoleDriver.JolpicaId];
        race.Results = results.Drivers
            .Select(result => new RaceResult
            {
                Driver = drivers[result.Driver.JolpicaId],
                Position = result.Position,
                PositionText = result.PositionText,
                Status = result.Status,
                FastestLapRank = result.FastestLapRank,
            })
            .ToList();
        await db.SaveChangesAsync(cancellationToken);
    }
}
