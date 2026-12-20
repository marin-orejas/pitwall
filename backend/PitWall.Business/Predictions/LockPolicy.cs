using PitWall.Data.Entities;

namespace PitWall.Business.Predictions;

public class LockPolicy(TimeProvider timeProvider)
{
    public static DateTimeOffset? LocksAt(Race race) =>
        StartOf(race, SessionType.Qualifying) ?? StartOf(race, SessionType.Race);

    public bool IsLocked(Race race) => LocksAt(race) <= timeProvider.GetUtcNow();

    private static DateTimeOffset? StartOf(Race race, SessionType type) =>
        race.Sessions.SingleOrDefault(s => s.Type == type)?.StartsAt.ToUniversalTime();
}
