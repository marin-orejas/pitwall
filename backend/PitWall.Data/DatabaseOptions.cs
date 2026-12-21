namespace PitWall.Data;

public sealed class DatabaseOptions
{
    public const string SectionName = "ConnectionStrings";

    public string? PitWall { get; set; }
}
