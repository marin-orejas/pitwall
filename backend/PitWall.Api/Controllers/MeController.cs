using System.Security.Claims;
using Microsoft.AspNetCore.Mvc;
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
        var firebaseUid = User.FindFirstValue("sub");
        if (string.IsNullOrEmpty(firebaseUid))
        {
            return Unauthorized();
        }

        var profile = await userService.GetOrCreateAsync(
            firebaseUid,
            User.FindFirstValue("email"),
            User.FindFirstValue("name"),
            cancellationToken);
        return new MeResponse(profile.Id, profile.Email, profile.DisplayName, profile.CreatedAt);
    }
}
