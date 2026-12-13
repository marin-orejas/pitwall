using PitWall.Data.Entities;

namespace PitWall.Data.Races;

public record ScheduledRace(
    int Season,
    string CircuitId,
    int Round,
    string Name,
    string CircuitName,
    string Locality,
    string Country,
    IReadOnlyList<ScheduledSession> Sessions);

public record ScheduledSession(SessionType Type, DateTimeOffset StartsAt);
