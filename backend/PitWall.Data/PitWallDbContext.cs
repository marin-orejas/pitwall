using Microsoft.EntityFrameworkCore;
using PitWall.Data.Entities;

namespace PitWall.Data;

public class PitWallDbContext(DbContextOptions<PitWallDbContext> options) : DbContext(options)
{
    public DbSet<User> Users => Set<User>();

    public DbSet<Race> Races => Set<Race>();

    public DbSet<Session> Sessions => Set<Session>();

    public DbSet<Driver> Drivers => Set<Driver>();

    protected override void OnModelCreating(ModelBuilder modelBuilder)
    {
        modelBuilder.Entity<Race>(race =>
        {
            race.HasIndex(r => new { r.Season, r.CircuitId }).IsUnique();
            race.Property(r => r.CircuitId).HasMaxLength(Race.CircuitIdMaxLength);
            race.Property(r => r.Name).HasMaxLength(Race.NameMaxLength);
            race.Property(r => r.CircuitName).HasMaxLength(Race.NameMaxLength);
            race.Property(r => r.Locality).HasMaxLength(Race.NameMaxLength);
            race.Property(r => r.Country).HasMaxLength(Race.NameMaxLength);
            race.HasMany(r => r.Sessions).WithOne().HasForeignKey(s => s.RaceId).OnDelete(DeleteBehavior.Cascade);
        });

        modelBuilder.Entity<Session>(session =>
        {
            session.HasIndex(s => new { s.RaceId, s.Type }).IsUnique();
            session.Property(s => s.Type).HasConversion<string>().HasMaxLength(Session.TypeMaxLength);
        });

        modelBuilder.Entity<Driver>(driver =>
        {
            driver.HasIndex(d => d.JolpicaId).IsUnique();
            driver.Property(d => d.JolpicaId).HasMaxLength(Driver.JolpicaIdMaxLength);
            driver.Property(d => d.Code).HasMaxLength(Driver.CodeMaxLength);
            driver.Property(d => d.GivenName).HasMaxLength(Driver.NameMaxLength);
            driver.Property(d => d.FamilyName).HasMaxLength(Driver.NameMaxLength);
            driver.Property(d => d.Nationality).HasMaxLength(Driver.NameMaxLength);
        });

        modelBuilder.Entity<User>(user =>
        {
            user.Property(u => u.FirebaseUid).HasMaxLength(User.FirebaseUidMaxLength);
            user.HasIndex(u => u.FirebaseUid).IsUnique();
            user.Property(u => u.Email).HasMaxLength(User.EmailMaxLength);
            user.Property(u => u.DisplayName).HasMaxLength(User.DisplayNameMaxLength);
        });
    }
}
