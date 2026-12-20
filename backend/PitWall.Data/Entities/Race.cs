namespace PitWall.Data.Entities;

public class Race
{
    public const int NameMaxLength = 100;
    public const int CircuitIdMaxLength = 64;

    public int Id { get; set; }

    public int Season { get; set; }

    public required string CircuitId { get; set; }

    public int Round { get; set; }

    public required string Name { get; set; }

    public required string CircuitName { get; set; }

    public required string Locality { get; set; }

    public required string Country { get; set; }

    public bool IsCancelled { get; set; }

    public int? PoleDriverId { get; set; }

    public Driver? PoleDriver { get; set; }

    public List<Session> Sessions { get; set; } = [];

    public List<RaceResult> Results { get; set; } = [];

    public bool HasResults => PoleDriverId is not null;

    public DateTimeOffset? StartOf(SessionType type) =>
        Sessions.SingleOrDefault(s => s.Type == type)?.StartsAt.ToUniversalTime();
}
