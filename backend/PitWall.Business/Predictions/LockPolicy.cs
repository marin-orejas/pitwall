using PitWall.Data.Entities;

namespace PitWall.Business.Predictions;

public class LockPolicy(TimeProvider timeProvider)
{
    public static DateTimeOffset? LocksAt(Race race) =>
        race.StartOf(SessionType.Qualifying) ?? race.StartOf(SessionType.Race);

    public bool IsLocked(Race race) =>
        race.PoleDriverId is not null || LocksAt(race) <= timeProvider.GetUtcNow();
}
