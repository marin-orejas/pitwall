namespace PitWall.Data.Entities;

public class User
{
    public int Id { get; set; }

    public required string FirebaseUid { get; set; }

    public string? Email { get; set; }

    public string? DisplayName { get; set; }

    public DateTimeOffset CreatedAt { get; set; }
}
