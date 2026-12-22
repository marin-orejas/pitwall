using PitWall.Data.Entities;
using PitWall.Data.Users;

namespace PitWall.Business.Users;

public class UserService(UserRepository users, TimeProvider timeProvider)
{
    public async Task<UserProfile> GetOrCreateAsync(
        string firebaseUid,
        string? email,
        string? displayName,
        CancellationToken cancellationToken)
    {
        var user = await users.FindByFirebaseUidAsync(firebaseUid, cancellationToken);
        if (user is null)
        {
            user = new User
            {
                FirebaseUid = firebaseUid,
                Email = email?.Length <= User.EmailMaxLength ? email : null,
                DisplayName = CleanDisplayName(displayName),
                CreatedAt = timeProvider.GetUtcNow(),
            };
            await users.AddAsync(user, cancellationToken);
        }

        return new UserProfile(user.Id, user.Email, user.DisplayName, user.CreatedAt);
    }

    private static string? CleanDisplayName(string? displayName)
    {
        var name = string.Concat((displayName ?? string.Empty).Where(c => !char.IsControl(c))).Trim();
        if (name.Length == 0)
        {
            return null;
        }

        return name.Length > User.DisplayNameMaxLength ? name[..User.DisplayNameMaxLength] : name;
    }
}
