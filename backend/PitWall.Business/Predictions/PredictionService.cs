using PitWall.Business.Scoring;
using PitWall.Data.Entities;
using PitWall.Data.Predictions;
using PitWall.Data.Races;

namespace PitWall.Business.Predictions;

public class PredictionService(
    PredictionRepository predictions,
    DriverRepository drivers,
    RaceRepository races,
    LockPolicy lockPolicy)
{
    public async Task<IReadOnlyList<DriverSummary>> GetDriversAsync(CancellationToken cancellationToken)
    {
        var active = await drivers.GetActiveAsync(cancellationToken);
        return active.Select(DriverSummary.From).ToList();
    }

    public async Task<PredictionPicks?> GetAsync(int userId, int raceId, CancellationToken cancellationToken)
    {
        var prediction = await predictions.FindAsync(userId, raceId, cancellationToken);
        return prediction is null ? null : PredictionPicks.From(prediction);
    }

    public async Task<PredictionResult?> GetResultAsync(int userId, int raceId, CancellationToken cancellationToken)
    {
        var prediction = await predictions.FindScoredAsync(userId, raceId, cancellationToken);
        if (prediction is null)
        {
            return null;
        }

        var race = prediction.Race!;
        var outcome = RaceOutcome.From(race);
        var names = race.Results.ToDictionary(r => r.DriverId, r => DriverSummary.From(r.Driver!));
        return new PredictionResult(
            DriverSummary.From(race.PoleDriver!),
            outcome.Podium.Select(driverId => names[driverId]).ToList(),
            outcome.FastestLapDriverId is { } fastestLapDriverId ? names[fastestLapDriverId] : null,
            prediction.Scores.Sum(s => s.Points),
            prediction.Scores.OrderBy(s => s.Rule).Select(s => new RuleScore(s.Rule, s.Points)).ToList());
    }

    public async Task<SavePredictionResult> SaveAsync(
        int userId,
        int raceId,
        PredictionPicks picks,
        CancellationToken cancellationToken)
    {
        var race = await races.FindAsync(raceId, cancellationToken);
        if (race is null)
        {
            return new SavePredictionResult(SavePredictionStatus.RaceNotFound, []);
        }

        if (lockPolicy.IsLocked(race))
        {
            return new SavePredictionResult(SavePredictionStatus.Locked, []);
        }

        var errors = Validate(picks, await drivers.GetActiveAsync(cancellationToken));
        if (errors.Count > 0)
        {
            return new SavePredictionResult(SavePredictionStatus.Invalid, errors);
        }

        var prediction = new Prediction
        {
            UserId = userId,
            RaceId = raceId,
            PoleDriverId = picks.PoleDriverId,
            FirstDriverId = picks.FirstDriverId,
            SecondDriverId = picks.SecondDriverId,
            ThirdDriverId = picks.ThirdDriverId,
            FastestLapDriverId = picks.FastestLapDriverId,
        };
        await predictions.SaveAsync(prediction, cancellationToken);
        return new SavePredictionResult(SavePredictionStatus.Saved, []);
    }

    private static List<PredictionError> Validate(PredictionPicks picks, List<Driver> activeDrivers)
    {
        (string Field, int DriverId)[] fields =
        [
            (nameof(picks.PoleDriverId), picks.PoleDriverId),
            (nameof(picks.FirstDriverId), picks.FirstDriverId),
            (nameof(picks.SecondDriverId), picks.SecondDriverId),
            (nameof(picks.ThirdDriverId), picks.ThirdDriverId),
            (nameof(picks.FastestLapDriverId), picks.FastestLapDriverId),
        ];
        var unavailable = fields
            .Where(field => activeDrivers.TrueForAll(d => d.Id != field.DriverId))
            .Select(field => new PredictionError(field.Field, "The driver is not on the list of drivers."))
            .ToList();
        if (unavailable.Count > 0)
        {
            return unavailable;
        }

        return fields[1..4]
            .GroupBy(field => field.DriverId)
            .SelectMany(sameDriver => sameDriver.Skip(1))
            .Select(field => new PredictionError(field.Field, "The driver is already on another podium place."))
            .ToList();
    }
}
