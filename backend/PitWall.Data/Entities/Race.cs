namespace PitWall.Data.Entities;

public class Race
{
    public const int NameMaxLength = 100;

    public int Id { get; set; }

    public int Season { get; set; }

    public int Round { get; set; }

    public required string Name { get; set; }

    public required string CircuitName { get; set; }

    public required string Locality { get; set; }

    public required string Country { get; set; }

    public List<Session> Sessions { get; set; } = [];
}
