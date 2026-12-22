using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.RateLimiting;
using PitWall.Api.Authentication;
using PitWall.Api.Contracts;
using PitWall.Api.RateLimiting;
using PitWall.Business.Predictions;
using PitWall.Business.Races;
using PitWall.Business.Users;

namespace PitWall.Api.Controllers;

[ApiController]
[Route("api/races/{raceId:int}/prediction")]
public class PredictionController(PredictionService predictionService, RaceService raceService, UserService userService)
    : ControllerBase
{
    [HttpGet]
    public async Task<ActionResult<PredictionResponse>> Get(int raceId, CancellationToken cancellationToken)
    {
        var user = await userService.GetOrCreateAsync(User, cancellationToken);
        if (user is null)
        {
            return Unauthorized();
        }

        if (await raceService.GetWeekendAsync(raceId, cancellationToken) is null)
        {
            return NotFound();
        }

        var picks = await predictionService.GetAsync(user.Id, raceId, cancellationToken);
        if (picks is null)
        {
            return NoContent();
        }

        var result = await predictionService.GetResultAsync(user.Id, raceId, cancellationToken);
        return new PredictionResponse(
            picks.PoleDriverId, picks.FirstDriverId, picks.SecondDriverId, picks.ThirdDriverId, picks.FastestLapDriverId,
            result is null ? null : ToResponse(result));
    }

    [HttpPut]
    [EnableRateLimiting(WriteRateLimit.PolicyName)]
    public async Task<IActionResult> Put(int raceId, PredictionRequest request, CancellationToken cancellationToken)
    {
        var user = await userService.GetOrCreateAsync(User, cancellationToken);
        if (user is null)
        {
            return Unauthorized();
        }

        var picks = new PredictionPicks(
            request.PoleDriverId.GetValueOrDefault(),
            request.FirstDriverId.GetValueOrDefault(),
            request.SecondDriverId.GetValueOrDefault(),
            request.ThirdDriverId.GetValueOrDefault(),
            request.FastestLapDriverId.GetValueOrDefault());
        var result = await predictionService.SaveAsync(user.Id, raceId, picks, cancellationToken);
        switch (result.Status)
        {
            case SavePredictionStatus.RaceNotFound:
                return NotFound();
            case SavePredictionStatus.Locked:
                return Conflict();
            case SavePredictionStatus.Invalid:
                foreach (var error in result.Errors)
                {
                    ModelState.AddModelError(error.Field, error.Message);
                }

                return ValidationProblem(ModelState);
            default:
                return NoContent();
        }
    }

    private static PredictionResultResponse ToResponse(PredictionResult result) =>
        new(
            DriverResponse.From(result.Pole),
            result.Podium.Select(DriverResponse.From).ToList(),
            result.FastestLap is null ? null : DriverResponse.From(result.FastestLap),
            result.Points,
            result.Scores.Select(s => new RuleScoreResponse(s.Rule, s.Points)).ToList());
}
