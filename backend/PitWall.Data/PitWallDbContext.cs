using Microsoft.EntityFrameworkCore;
using PitWall.Data.Entities;

namespace PitWall.Data;

public class PitWallDbContext(DbContextOptions<PitWallDbContext> options) : DbContext(options)
{
    public DbSet<User> Users => Set<User>();

    protected override void OnModelCreating(ModelBuilder modelBuilder)
    {
        modelBuilder.Entity<User>(user =>
        {
            user.Property(u => u.FirebaseUid).HasMaxLength(User.FirebaseUidMaxLength);
            user.HasIndex(u => u.FirebaseUid).IsUnique();
            user.Property(u => u.Email).HasMaxLength(User.EmailMaxLength);
            user.Property(u => u.DisplayName).HasMaxLength(User.DisplayNameMaxLength);
        });
    }
}
