namespace PitWall.Data.Entities;

public class User
{
    public const int FirebaseUidMaxLength = 128;
    public const int EmailMaxLength = 320;
    public const int DisplayNameMaxLength = 256;

    public int Id { get; set; }

    public required string FirebaseUid { get; set; }

    public string? Email { get; set; }

    public string? DisplayName { get; set; }

    public DateTimeOffset CreatedAt { get; set; }
}
