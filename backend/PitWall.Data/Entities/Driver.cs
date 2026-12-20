namespace PitWall.Data.Entities;

public class Driver
{
    public const int JolpicaIdMaxLength = 64;
    public const int CodeMaxLength = 3;
    public const int NameMaxLength = 100;

    public int Id { get; set; }

    public required string JolpicaId { get; set; }

    public int? PermanentNumber { get; set; }

    public string? Code { get; set; }

    public required string GivenName { get; set; }

    public required string FamilyName { get; set; }

    public required string Nationality { get; set; }

    public bool IsActive { get; set; }
}
