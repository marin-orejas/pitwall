using Microsoft.Extensions.Time.Testing;
using PitWall.Business.Predictions;
using PitWall.Data.Entities;

namespace PitWall.Tests.Business;

public class LockPolicyTests
{
    private static readonly DateTimeOffset VegasQualifyingStart = Utc(2026, 11, 21, 4, 0);
    private static readonly DateTimeOffset VegasRaceStart = Utc(2026, 11, 22, 4, 0);
    private static readonly DateTimeOffset ShanghaiSprintQualifyingStart = Utc(2026, 3, 13, 7, 30);
    private static readonly DateTimeOffset ShanghaiSprintStart = Utc(2026, 3, 14, 3, 0);
    private static readonly DateTimeOffset ShanghaiQualifyingStart = Utc(2026, 3, 14, 7, 0);
    private static readonly DateTimeOffset ShanghaiRaceStart = Utc(2026, 3, 15, 7, 0);

    [Fact]
    public void LasVegasIsOpenJustBeforeMainQualifying()
    {
        var policy = PolicyAt(VegasQualifyingStart.AddTicks(-1));

        Assert.False(policy.IsLocked(LasVegas()));
    }

    [Fact]
    public void LasVegasLocksAtTheExactStartOfMainQualifying()
    {
        var policy = PolicyAt(VegasQualifyingStart);

        Assert.True(policy.IsLocked(LasVegas()));
    }

    [Fact]
    public void SprintWeekendIsOpenWhenSprintQualifyingStarts()
    {
        var policy = PolicyAt(ShanghaiSprintQualifyingStart);

        Assert.False(policy.IsLocked(Shanghai()));
    }

    [Fact]
    public void SprintWeekendIsOpenAfterTheSprint()
    {
        var policy = PolicyAt(ShanghaiSprintStart.AddHours(1));

        Assert.False(policy.IsLocked(Shanghai()));
    }

    [Fact]
    public void SprintWeekendLocksAtMainQualifying()
    {
        var policy = PolicyAt(ShanghaiQualifyingStart);

        Assert.True(policy.IsLocked(Shanghai()));
    }

    [Fact]
    public void LockTimeDoesNotDependOnSessionOrder()
    {
        var race = Shanghai();
        race.Sessions.Reverse();

        Assert.Equal(ShanghaiQualifyingStart, LockPolicy.LocksAt(race));
    }

    [Fact]
    public void LocksAtRaceStartWithoutMainQualifying()
    {
        var race = NewRace(
            (SessionType.SprintQualifying, ShanghaiSprintQualifyingStart),
            (SessionType.Sprint, ShanghaiSprintStart),
            (SessionType.Race, ShanghaiRaceStart));

        Assert.Equal(ShanghaiRaceStart, LockPolicy.LocksAt(race));
    }

    [Fact]
    public void HasNoLockTimeWithoutMainQualifyingAndRace()
    {
        var race = NewRace((SessionType.SprintQualifying, ShanghaiSprintQualifyingStart));

        Assert.Null(LockPolicy.LocksAt(race));
    }

    [Fact]
    public void IsOpenWithoutLockTime()
    {
        var policy = PolicyAt(ShanghaiRaceStart);

        Assert.False(policy.IsLocked(NewRace()));
    }

    [Fact]
    public void RaceWithResultsIsLockedWithoutSessionTimes()
    {
        var policy = PolicyAt(VegasRaceStart);
        var race = NewRace();
        race.PoleDriverId = 1;

        Assert.True(policy.IsLocked(race));
    }

    [Fact]
    public void RaceWithResultsStaysLockedWhenTheClockMovesBackBeforeMainQualifying()
    {
        var policy = PolicyAt(VegasQualifyingStart.AddDays(-1));
        var race = LasVegas();
        race.PoleDriverId = 1;

        Assert.True(policy.IsLocked(race));
    }

    private static LockPolicy PolicyAt(DateTimeOffset now) => new(new FakeTimeProvider(now));

    private static Race LasVegas() =>
        NewRace((SessionType.Qualifying, VegasQualifyingStart), (SessionType.Race, VegasRaceStart));

    private static Race Shanghai() =>
        NewRace(
            (SessionType.SprintQualifying, ShanghaiSprintQualifyingStart),
            (SessionType.Sprint, ShanghaiSprintStart),
            (SessionType.Qualifying, ShanghaiQualifyingStart),
            (SessionType.Race, ShanghaiRaceStart));

    private static Race NewRace(params (SessionType Type, DateTimeOffset StartsAt)[] sessions) =>
        new()
        {
            Season = 2026,
            CircuitId = "circuit",
            Round = 1,
            Name = "Test GP",
            CircuitName = "Test circuit",
            Locality = "Test city",
            Country = "Test country",
            Sessions = [.. sessions.Select(s => new Session { Type = s.Type, StartsAt = s.StartsAt })],
        };

    private static DateTimeOffset Utc(int year, int month, int day, int hour, int minute) =>
        new(year, month, day, hour, minute, 0, TimeSpan.Zero);
}
