namespace PitWall.Business.Users;

public record UserProfile(int Id, string? Email, string? DisplayName, DateTimeOffset CreatedAt);
