using Microsoft.EntityFrameworkCore;
using PitWall.Data.Entities;

namespace PitWall.Data.Races;

public class CalendarRepository(PitWallDbContext db, TimeProvider timeProvider)
{
    public async Task SaveAsync(
        IReadOnlyList<ScheduledRace> races,
        IReadOnlyList<SeasonDriver> drivers,
        CancellationToken cancellationToken)
    {
        await SaveRacesAsync(races, cancellationToken);
        await SaveDriversAsync(drivers, cancellationToken);
        await db.SaveChangesAsync(cancellationToken);
    }

    private async Task SaveRacesAsync(IReadOnlyList<ScheduledRace> races, CancellationToken cancellationToken)
    {
        var seasons = races.Select(r => r.Season).Distinct().ToList();
        var existing = await db.Races
            .Include(r => r.Sessions)
            .Where(r => seasons.Contains(r.Season))
            .ToListAsync(cancellationToken);

        foreach (var scheduled in races)
        {
            var race = existing.Find(r => r.Season == scheduled.Season && r.CircuitId == scheduled.CircuitId);
            if (race is null)
            {
                race = new Race
                {
                    Season = scheduled.Season,
                    CircuitId = scheduled.CircuitId,
                    Round = scheduled.Round,
                    Name = scheduled.Name,
                    CircuitName = scheduled.CircuitName,
                    Locality = scheduled.Locality,
                    Country = scheduled.Country,
                };
                db.Races.Add(race);
                existing.Add(race);
            }
            else
            {
                race.Round = scheduled.Round;
                race.Name = scheduled.Name;
                race.CircuitName = scheduled.CircuitName;
                race.Locality = scheduled.Locality;
                race.Country = scheduled.Country;
                race.IsCancelled = false;
            }

            SaveSessions(race, scheduled.Sessions);
        }

        foreach (var race in existing.Where(r => !races.Any(s => s.Season == r.Season && s.CircuitId == r.CircuitId)))
        {
            race.IsCancelled = true;
        }
    }

    private void SaveSessions(Race race, IReadOnlyList<ScheduledSession> sessions)
    {
        var now = timeProvider.GetUtcNow();
        race.Sessions.RemoveAll(session => session.StartsAt > now && sessions.All(s => s.Type != session.Type));
        foreach (var scheduled in sessions)
        {
            var session = race.Sessions.Find(s => s.Type == scheduled.Type);
            if (session is null)
            {
                race.Sessions.Add(new Session { Type = scheduled.Type, StartsAt = scheduled.StartsAt });
            }
            else
            {
                session.StartsAt = scheduled.StartsAt;
            }
        }
    }

    private async Task SaveDriversAsync(IReadOnlyList<SeasonDriver> drivers, CancellationToken cancellationToken)
    {
        if (drivers.Count == 0)
        {
            return;
        }

        var existing = await db.Drivers.ToDictionaryAsync(d => d.JolpicaId, cancellationToken);
        foreach (var driver in existing.Values)
        {
            driver.IsActive = false;
        }

        foreach (var scheduled in drivers)
        {
            if (existing.TryGetValue(scheduled.JolpicaId, out var driver))
            {
                driver.PermanentNumber = scheduled.PermanentNumber;
                driver.Code = scheduled.Code;
                driver.GivenName = scheduled.GivenName;
                driver.FamilyName = scheduled.FamilyName;
                driver.Nationality = scheduled.Nationality;
            }
            else
            {
                driver = new Driver
                {
                    JolpicaId = scheduled.JolpicaId,
                    PermanentNumber = scheduled.PermanentNumber,
                    Code = scheduled.Code,
                    GivenName = scheduled.GivenName,
                    FamilyName = scheduled.FamilyName,
                    Nationality = scheduled.Nationality,
                };
                db.Drivers.Add(driver);
                existing.Add(driver.JolpicaId, driver);
            }

            driver.IsActive = true;
        }
    }
}
