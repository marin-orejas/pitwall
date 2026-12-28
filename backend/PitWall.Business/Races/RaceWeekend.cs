using PitWall.Data.Entities;

namespace PitWall.Business.Races;

public enum RaceStatus
{
    Upcoming,
    Completed,
}

public record RaceSummary(
    int Id,
    int Season,
    int Round,
    string Name,
    string Locality,
    string Country,
    DateTimeOffset? RaceStartsAt,
    RaceStatus Status);

public record RaceWeekend(
    int Id,
    int Season,
    int Round,
    string Name,
    string CircuitName,
    string Locality,
    string Country,
    RaceStatus Status,
    DateTimeOffset? PredictionLocksAt,
    bool HasResults,
    IReadOnlyList<RaceSession> Sessions);

public record RaceSession(SessionType Type, DateTimeOffset StartsAt);
