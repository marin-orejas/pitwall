using Microsoft.EntityFrameworkCore;
using PitWall.Data;
using PitWall.Data.Entities;

namespace PitWall.Business.Users;

public class UserService(PitWallDbContext db, TimeProvider timeProvider)
{
    public async Task<UserProfile> GetOrCreateAsync(
        string firebaseUid,
        string? email,
        string? displayName,
        CancellationToken cancellationToken)
    {
        var user = await db.Users.AsNoTracking()
            .SingleOrDefaultAsync(u => u.FirebaseUid == firebaseUid, cancellationToken);
        if (user is null)
        {
            user = new User
            {
                FirebaseUid = firebaseUid,
                Email = email,
                DisplayName = displayName,
                CreatedAt = timeProvider.GetUtcNow(),
            };
            db.Users.Add(user);
            await db.SaveChangesAsync(cancellationToken);
        }

        return new UserProfile(user.Id, user.Email, user.DisplayName, user.CreatedAt);
    }
}
