namespace PitWall.Data.Entities;

public class Prediction
{
    public int Id { get; set; }

    public int UserId { get; set; }

    public int RaceId { get; set; }

    public Race? Race { get; set; }

    public int PoleDriverId { get; set; }

    public int FirstDriverId { get; set; }

    public int SecondDriverId { get; set; }

    public int ThirdDriverId { get; set; }

    public int FastestLapDriverId { get; set; }

    public List<PredictionScore> Scores { get; set; } = [];
}
