namespace PitWall.Api.Contracts;

public record ClockRequest(DateTimeOffset? UtcNow, int? AdvanceMinutes);
