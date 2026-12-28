using Microsoft.AspNetCore.Mvc;
using PitWall.Api.Contracts;
using PitWall.Business.Races;

namespace PitWall.Api.Controllers;

[ApiController]
[Route("api/races")]
public class RacesController(RaceService raceService) : ControllerBase
{
    [HttpGet]
    public async Task<IReadOnlyList<RaceSummaryResponse>> GetAll(CancellationToken cancellationToken)
    {
        var races = await raceService.GetCalendarAsync(cancellationToken);
        return races
            .Select(r => new RaceSummaryResponse(r.Id, r.Season, r.Round, r.Name, r.Locality, r.Country, r.RaceStartsAt, r.Status))
            .ToList();
    }

    [HttpGet("{id:int}")]
    public async Task<ActionResult<RaceDetailResponse>> Get(int id, CancellationToken cancellationToken)
    {
        var race = await raceService.GetWeekendAsync(id, cancellationToken);
        if (race is null)
        {
            return NotFound();
        }

        return new RaceDetailResponse(
            race.Id, race.Season, race.Round, race.Name, race.CircuitName, race.Locality, race.Country, race.Status,
            race.PredictionLocksAt, race.HasResults, race.Sessions.Select(s => new SessionResponse(s.Type, s.StartsAt)).ToList());
    }
}
