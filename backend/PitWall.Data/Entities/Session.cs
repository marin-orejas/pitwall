namespace PitWall.Data.Entities;

public class Session
{
    public const int TypeMaxLength = 20;

    public int Id { get; set; }

    public int RaceId { get; set; }

    public SessionType Type { get; set; }

    public DateTimeOffset StartsAt { get; set; }
}
