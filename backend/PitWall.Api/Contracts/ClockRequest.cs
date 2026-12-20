namespace PitWall.Api.Contracts;

public record ClockRequest(DateTimeOffset? UtcNow = null, int? AdvanceMinutes = null);
