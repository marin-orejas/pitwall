using PitWall.Business.Predictions;

namespace PitWall.Business.Leagues;

public enum LeagueRaceStatus
{
    Open,
    AwaitingResults,
    Scored,
}

public record LeagueRace(string RaceName, LeagueRaceStatus Status, IReadOnlyList<MemberRace> Members);

public record MemberRace(
    int UserId,
    string? DisplayName,
    bool IsCurrentUser,
    bool HasPrediction,
    MemberPicks? Picks,
    int? Points);

public record MemberPicks(
    DriverSummary Pole,
    DriverSummary First,
    DriverSummary Second,
    DriverSummary Third,
    DriverSummary FastestLap);

public enum GetLeagueRaceStatus
{
    Found,
    NotMember,
    RaceNotFound,
}

public record GetLeagueRaceResult(GetLeagueRaceStatus Status, LeagueRace? Race = null);
