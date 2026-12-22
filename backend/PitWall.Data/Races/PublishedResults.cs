namespace PitWall.Data.Races;

public record PublishedResults(SeasonDriver PoleDriver, IReadOnlyList<DriverResult> Drivers);

public record DriverResult(
    SeasonDriver Driver,
    int Position,
    string PositionText,
    string Status,
    int? FastestLapRank);
