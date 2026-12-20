using PitWall.Data.Entities;

namespace PitWall.Business.Predictions;

public class LockPolicy(TimeProvider timeProvider)
{
    public static DateTimeOffset? LocksAt(Race race) =>
        race.StartOf(SessionType.Qualifying) ?? race.StartOf(SessionType.Race);

    public bool IsLocked(Race race) => LocksAt(race) <= timeProvider.GetUtcNow();
}
