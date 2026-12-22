using PitWall.Business.Scoring;
using PitWall.Data.Entities;

namespace PitWall.Tests.Business;

public class RaceOutcomeTests
{
    private const int Verstappen = 1;
    private const int Norris = 2;
    private const int Piastri = 3;
    private const int Antonelli = 4;
    private const int Lawson = 5;
    private const int Lindblad = 6;
    private const int Albon = 7;

    [Fact]
    public void TakesPoleFromQualifyingWhenAnotherDriverWins()
    {
        var outcome = RaceOutcome.From(LasVegas());

        Assert.Equal(Antonelli, outcome.PoleDriverId);
    }

    [Fact]
    public void PodiumFollowsPlacesAndNotTheOrderOfResults()
    {
        var race = LasVegas();
        race.Results.Reverse();

        var outcome = RaceOutcome.From(race);

        Assert.Equal([Verstappen, Norris, Piastri], outcome.Podium);
    }

    [Theory]
    [InlineData("R", "Retired")]
    [InlineData("D", "Disqualified")]
    [InlineData("W", "Did not start")]
    [InlineData("N", "Not classified")]
    [InlineData("R", "Finished")]
    public void UnclassifiedDriverIsNotOnThePodium(string positionText, string status)
    {
        var race = NewRace(
            Result(Verstappen, 1, "1"),
            Result(Norris, 2, "2"),
            Result(Lindblad, 3, positionText, status));

        var outcome = RaceOutcome.From(race);

        Assert.Equal([Verstappen, Norris], outcome.Podium);
    }

    [Fact]
    public void ClassifiedDriverWhoRetiredStaysOnThePodium()
    {
        var race = NewRace(
            Result(Verstappen, 1, "1"),
            Result(Norris, 2, "2"),
            Result(Piastri, 3, "3", "Retired"));

        var outcome = RaceOutcome.From(race);

        Assert.Equal([Verstappen, Norris, Piastri], outcome.Podium);
    }

    [Fact]
    public void FastestLapBelongsToTheDriverWithRankOneOutsideThePodium()
    {
        var outcome = RaceOutcome.From(LasVegas());

        Assert.Equal(Lawson, outcome.FastestLapDriverId);
    }

    [Fact]
    public void HasNoFastestLapDriverWhenNobodyHasRankOne()
    {
        var race = NewRace(Result(Verstappen, 1, "1", rank: 2), Result(Norris, 2, "2", rank: null));

        var outcome = RaceOutcome.From(race);

        Assert.Null(outcome.FastestLapDriverId);
    }

    private static Race LasVegas() =>
        NewRace(
            Result(Verstappen, 1, "1", rank: 9),
            Result(Norris, 2, "2", rank: 4),
            Result(Piastri, 3, "3", rank: 8),
            Result(Antonelli, 4, "4", rank: 6),
            Result(Lawson, 14, "14", rank: 1),
            Result(Lindblad, 20, "R", "Retired", 16),
            Result(Albon, 22, "W", "Did not start"));

    private static Race NewRace(params RaceResult[] results) =>
        new()
        {
            Season = 2026,
            CircuitId = "vegas",
            Round = 21,
            Name = "Las Vegas Grand Prix",
            CircuitName = "Las Vegas Strip Street Circuit",
            Locality = "Las Vegas",
            Country = "United States",
            PoleDriverId = Antonelli,
            Results = [.. results],
        };

    private static RaceResult Result(
        int driverId, int position, string positionText, string status = "Finished", int? rank = null) =>
        new()
        {
            DriverId = driverId,
            Position = position,
            PositionText = positionText,
            Status = status,
            FastestLapRank = rank,
        };
}
