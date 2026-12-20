using PitWall.Business.Predictions;
using PitWall.Business.Scoring;
using PitWall.Data.Entities;

namespace PitWall.Tests.Business;

public class ScoringRuleTests
{
    private const int Verstappen = 1;
    private const int Norris = 2;
    private const int Piastri = 3;
    private const int Antonelli = 4;
    private const int Lawson = 5;
    private const int Lindblad = 6;
    private const int Albon = 7;

    private static readonly RaceOutcome LasVegas = new(Antonelli, [Verstappen, Norris, Piastri], Lawson);

    [Theory]
    [InlineData(Antonelli, 3)]
    [InlineData(Verstappen, 0)]
    public void PoleGivesThreePointsOnlyForThePoleDriver(int pick, int expected)
    {
        var points = new PoleRule().Score(Picks(pole: pick), LasVegas);

        Assert.Equal(expected, points);
    }

    [Fact]
    public void PoleGivesNothingWhenOutcomeHasNoPoleDriver()
    {
        var points = new PoleRule().Score(Picks(), LasVegas with { PoleDriverId = null });

        Assert.Equal(0, points);
    }

    [Theory]
    [InlineData(Verstappen, Norris, Piastri, 15)]
    [InlineData(Verstappen, Norris, Antonelli, 10)]
    [InlineData(Verstappen, Piastri, Norris, 5)]
    [InlineData(Antonelli, Norris, Lawson, 5)]
    [InlineData(Antonelli, Lawson, Piastri, 5)]
    [InlineData(Norris, Piastri, Verstappen, 0)]
    [InlineData(Lindblad, Albon, Lawson, 0)]
    public void PodiumPositionGivesFivePointsPerDriverOnTheExactPlace(int first, int second, int third, int expected)
    {
        var points = new PodiumPositionRule().Score(Picks(first: first, second: second, third: third), LasVegas);

        Assert.Equal(expected, points);
    }

    [Theory]
    [InlineData(Norris, Piastri, Verstappen, 6)]
    [InlineData(Verstappen, Piastri, Norris, 4)]
    [InlineData(Verstappen, Antonelli, Norris, 2)]
    [InlineData(Antonelli, Verstappen, Lawson, 2)]
    [InlineData(Verstappen, Norris, Piastri, 0)]
    [InlineData(Lindblad, Albon, Lawson, 0)]
    public void PodiumDriverGivesTwoPointsPerTopThreeDriverOnAnotherPlace(int first, int second, int third, int expected)
    {
        var points = new PodiumDriverRule().Score(Picks(first: first, second: second, third: third), LasVegas);

        Assert.Equal(expected, points);
    }

    [Theory]
    [InlineData(Verstappen, Norris, Piastri, 5)]
    [InlineData(Verstappen, Piastri, Norris, 0)]
    [InlineData(Antonelli, Norris, Piastri, 0)]
    [InlineData(Verstappen, Antonelli, Piastri, 0)]
    [InlineData(Verstappen, Norris, Antonelli, 0)]
    public void FullPodiumGivesFivePointsOnlyWhenAllThreePlacesAreExact(int first, int second, int third, int expected)
    {
        var points = new FullPodiumRule().Score(Picks(first: first, second: second, third: third), LasVegas);

        Assert.Equal(expected, points);
    }

    [Theory]
    [InlineData(Lawson, 2)]
    [InlineData(Verstappen, 0)]
    public void FastestLapGivesTwoPointsOnlyForTheFastestLapDriver(int pick, int expected)
    {
        var points = new FastestLapRule().Score(Picks(fastestLap: pick), LasVegas);

        Assert.Equal(expected, points);
    }

    [Fact]
    public void OnlyFastestLapGivesNothingWhenRaceHasNoFastestLap() =>
        AssertPoints(LasVegas with { FastestLapDriverId = null }, pole: 3, position: 15, driver: 0, full: 5, fastestLap: 0);

    [Fact]
    public void ScoresPodiumWithOnlyTwoClassifiedDrivers() =>
        AssertPoints(LasVegas with { Podium = [Verstappen, Piastri] }, pole: 3, position: 5, driver: 2, full: 0, fastestLap: 2);

    [Fact]
    public void PodiumRulesGiveNothingWithoutClassifiedDrivers() =>
        AssertPoints(LasVegas with { Podium = [] }, pole: 3, position: 0, driver: 0, full: 0, fastestLap: 2);

    private static void AssertPoints(RaceOutcome outcome, int pole, int position, int driver, int full, int fastestLap)
    {
        IScoringRule[] rules =
            [new PoleRule(), new PodiumPositionRule(), new PodiumDriverRule(), new FullPodiumRule(), new FastestLapRule()];

        var points = rules.Select(r => (r.Rule, r.Score(Picks(), outcome)));

        Assert.Equal(
            [
                (ScoringRule.Pole, pole),
                (ScoringRule.PodiumPosition, position),
                (ScoringRule.PodiumDriver, driver),
                (ScoringRule.FullPodium, full),
                (ScoringRule.FastestLap, fastestLap),
            ],
            points);
    }

    private static PredictionPicks Picks(
        int pole = Antonelli,
        int first = Verstappen,
        int second = Norris,
        int third = Piastri,
        int fastestLap = Lawson) =>
        new(pole, first, second, third, fastestLap);
}
