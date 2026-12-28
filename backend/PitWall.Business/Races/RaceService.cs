using PitWall.Business.Predictions;
using PitWall.Data.Entities;
using PitWall.Data.Races;

namespace PitWall.Business.Races;

public class RaceService(RaceRepository races, TimeProvider timeProvider)
{
    public async Task<IReadOnlyList<RaceSummary>> GetCalendarAsync(CancellationToken cancellationToken)
    {
        var season = await races.GetLatestSeasonAsync(cancellationToken);
        return season
            .Select(race =>
            {
                var raceStartsAt = race.StartOf(SessionType.Race);
                return new RaceSummary(
                    race.Id, race.Season, race.Round, race.Name, race.Locality, race.Country,
                    raceStartsAt, StatusAt(raceStartsAt));
            })
            .ToList();
    }

    public async Task<RaceWeekend?> GetWeekendAsync(int id, CancellationToken cancellationToken)
    {
        var race = await races.FindAsync(id, cancellationToken);
        if (race is null)
        {
            return null;
        }

        var sessions = race.Sessions
            .OrderBy(s => s.StartsAt)
            .Select(s => new RaceSession(s.Type, s.StartsAt.ToUniversalTime()))
            .ToList();
        return new RaceWeekend(
            race.Id, race.Season, race.Round, race.Name, race.CircuitName, race.Locality, race.Country,
            StatusAt(race.StartOf(SessionType.Race)), LockPolicy.LocksAt(race), race.HasResults, sessions);
    }

    private RaceStatus StatusAt(DateTimeOffset? raceStartsAt) =>
        raceStartsAt <= timeProvider.GetUtcNow() ? RaceStatus.Completed : RaceStatus.Upcoming;
}
