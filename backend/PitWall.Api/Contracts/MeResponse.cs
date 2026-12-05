namespace PitWall.Api.Contracts;

public record MeResponse(int Id, string? Email, string? DisplayName, DateTimeOffset CreatedAt);
