using PitWall.Business.Races;
using PitWall.Data.Entities;

namespace PitWall.Api.Contracts;

public record RaceSummaryResponse(
    int Id,
    int Season,
    int Round,
    string Name,
    string Locality,
    string Country,
    DateTimeOffset? RaceStartsAt,
    RaceStatus Status);

public record RaceDetailResponse(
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
    IReadOnlyList<SessionResponse> Sessions);

public record SessionResponse(SessionType Type, DateTimeOffset StartsAt);
