namespace PitWall.Data.Entities;

public class RaceResult
{
    public const int PositionTextMaxLength = 10;
    public const int StatusMaxLength = 100;

    public int Id { get; set; }

    public int RaceId { get; set; }

    public int DriverId { get; set; }

    public Driver? Driver { get; set; }

    public int Position { get; set; }

    public required string PositionText { get; set; }

    public required string Status { get; set; }

    public int? FastestLapRank { get; set; }
}
