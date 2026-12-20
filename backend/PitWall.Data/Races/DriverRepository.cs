using Microsoft.EntityFrameworkCore;
using PitWall.Data.Entities;

namespace PitWall.Data.Races;

public class DriverRepository(PitWallDbContext db)
{
    public const int MaxDrivers = 100;

    public Task<List<Driver>> GetActiveAsync(CancellationToken cancellationToken) =>
        db.Drivers.AsNoTracking()
            .Where(d => d.IsActive)
            .OrderBy(d => d.FamilyName)
            .ThenBy(d => d.GivenName)
            .Take(MaxDrivers)
            .ToListAsync(cancellationToken);

    public Task<List<Driver>> GetByIdsAsync(IReadOnlyCollection<int> ids, CancellationToken cancellationToken) =>
        db.Drivers.AsNoTracking()
            .Where(d => ids.Contains(d.Id))
            .ToListAsync(cancellationToken);
}
