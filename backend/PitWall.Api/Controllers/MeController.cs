using Microsoft.AspNetCore.Mvc;
using PitWall.Api.Authentication;
using PitWall.Api.Contracts;
using PitWall.Business.Users;

namespace PitWall.Api.Controllers;

[ApiController]
[Route("api/me")]
public class MeController(UserService userService) : ControllerBase
{
    [HttpGet]
    public async Task<ActionResult<MeResponse>> Get(CancellationToken cancellationToken)
    {
        var profile = await userService.GetOrCreateAsync(User, cancellationToken);
        if (profile is null)
        {
            return Unauthorized();
        }

        return new MeResponse(profile.Id, profile.Email, profile.DisplayName, profile.CreatedAt);
    }
}
