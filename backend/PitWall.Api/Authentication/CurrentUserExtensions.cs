using System.Security.Claims;
using PitWall.Business.Users;

namespace PitWall.Api.Authentication;

public static class CurrentUserExtensions
{
    public static string? GetFirebaseUid(this ClaimsPrincipal principal) => principal.FindFirstValue("sub");

    public static async Task<UserProfile?> GetOrCreateAsync(
        this UserService userService,
        ClaimsPrincipal principal,
        CancellationToken cancellationToken)
    {
        var firebaseUid = principal.GetFirebaseUid();
        return string.IsNullOrEmpty(firebaseUid)
            ? null
            : await userService.GetOrCreateAsync(
                firebaseUid,
                principal.FindFirstValue("email"),
                principal.FindFirstValue("name"),
                cancellationToken);
    }
}
