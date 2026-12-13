using Microsoft.EntityFrameworkCore;
using PitWall.Data.Entities;

namespace PitWall.Data.Races;

public class RaceRepository(PitWallDbContext db)
{
    public const int MaxRacesPerSeason = 100;

    public async Task<List<Race>> GetLatestSeasonAsync(CancellationToken cancellationToken)
    {
        var activeRaces = db.Races.AsNoTracking().Where(r => !r.IsCancelled);
        var season = await activeRaces.MaxAsync(r => (int?)r.Season, cancellationToken);
        return await activeRaces
            .Include(r => r.Sessions)
            .Where(r => r.Season == season)
            .OrderBy(r => r.Round)
            .Take(MaxRacesPerSeason)
            .ToListAsync(cancellationToken);
    }

    public Task<Race?> FindAsync(int id, CancellationToken cancellationToken) =>
        db.Races.AsNoTracking()
            .Include(r => r.Sessions)
            .SingleOrDefaultAsync(r => r.Id == id && !r.IsCancelled, cancellationToken);
}
