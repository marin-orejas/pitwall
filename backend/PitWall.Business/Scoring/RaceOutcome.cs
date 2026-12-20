using PitWall.Data.Entities;

namespace PitWall.Business.Scoring;

public record RaceOutcome(int? PoleDriverId, IReadOnlyList<int> Podium, int? FastestLapDriverId)
{
    public static RaceOutcome From(Race race) =>
        new(
            race.PoleDriverId,
            race.Results
                .Where(r => r.PositionText is "1" or "2" or "3")
                .OrderBy(r => r.Position)
                .Select(r => r.DriverId)
                .ToList(),
            race.Results.FirstOrDefault(r => r.FastestLapRank == 1)?.DriverId);
}
