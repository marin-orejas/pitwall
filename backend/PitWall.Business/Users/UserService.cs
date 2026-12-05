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
                DisplayName = displayName?.Length > User.DisplayNameMaxLength
                    ? displayName[..User.DisplayNameMaxLength]
                    : displayName,
                CreatedAt = timeProvider.GetUtcNow(),
            };
            await users.AddAsync(user, cancellationToken);
        }

        return new UserProfile(user.Id, user.Email, user.DisplayName, user.CreatedAt);
    }
}
