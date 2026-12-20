using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.RateLimiting;
using PitWall.Api.Authentication;
using PitWall.Api.Contracts;
using PitWall.Api.RateLimiting;
using PitWall.Business.Leagues;
using PitWall.Business.Users;

namespace PitWall.Api.Controllers;

[ApiController]
[Route("api/leagues")]
public class LeaguesController(LeagueService leagueService, UserService userService) : ControllerBase
{
    [HttpGet]
    public async Task<ActionResult<IEnumerable<LeagueResponse>>> GetAll(CancellationToken cancellationToken)
    {
        var user = await userService.GetOrCreateAsync(User, cancellationToken);
        if (user is null)
        {
            return Unauthorized();
        }

        var leagues = await leagueService.GetForUserAsync(user.Id, cancellationToken);
        return leagues.Select(ToResponse).ToList();
    }

    [HttpPost]
    [EnableRateLimiting(WriteRateLimit.PolicyName)]
    public async Task<ActionResult<LeagueResponse>> Create(CreateLeagueRequest request, CancellationToken cancellationToken)
    {
        var user = await userService.GetOrCreateAsync(User, cancellationToken);
        if (user is null)
        {
            return Unauthorized();
        }

        var league = await leagueService.CreateAsync(user.Id, request.Name ?? string.Empty, cancellationToken);
        return StatusCode(StatusCodes.Status201Created, ToResponse(league));
    }

    [HttpPost("join")]
    [EnableRateLimiting(WriteRateLimit.JoinPolicyName)]
    public async Task<ActionResult<LeagueResponse>> Join(JoinLeagueRequest request, CancellationToken cancellationToken)
    {
        var user = await userService.GetOrCreateAsync(User, cancellationToken);
        if (user is null)
        {
            return Unauthorized();
        }

        var result = await leagueService.JoinAsync(user.Id, request.InviteCode ?? string.Empty, cancellationToken);
        return result switch
        {
            { Status: JoinLeagueStatus.AlreadyMember } => Conflict(),
            { League: { } league } => ToResponse(league),
            _ => NotFound(),
        };
    }

    private static LeagueResponse ToResponse(LeagueSummary league) => new(league.Id, league.Name, league.InviteCode);
}
