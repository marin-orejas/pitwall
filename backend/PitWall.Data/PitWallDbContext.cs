using Microsoft.EntityFrameworkCore;
using PitWall.Data.Entities;

namespace PitWall.Data;

public class PitWallDbContext(DbContextOptions<PitWallDbContext> options) : DbContext(options)
{
    public DbSet<User> Users => Set<User>();

    public DbSet<Race> Races => Set<Race>();

    public DbSet<Session> Sessions => Set<Session>();

    public DbSet<RaceResult> RaceResults => Set<RaceResult>();

    public DbSet<Driver> Drivers => Set<Driver>();

    public DbSet<Prediction> Predictions => Set<Prediction>();

    public DbSet<PredictionScore> PredictionScores => Set<PredictionScore>();

    public DbSet<League> Leagues => Set<League>();

    public DbSet<Membership> Memberships => Set<Membership>();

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
            race.HasMany(r => r.Results).WithOne().HasForeignKey(r => r.RaceId).OnDelete(DeleteBehavior.Cascade);
            race.HasOne(r => r.PoleDriver).WithMany().HasForeignKey(r => r.PoleDriverId).OnDelete(DeleteBehavior.Restrict);
        });

        modelBuilder.Entity<RaceResult>(result =>
        {
            result.HasIndex(r => new { r.RaceId, r.DriverId }).IsUnique();
            result.Property(r => r.PositionText).HasMaxLength(RaceResult.PositionTextMaxLength);
            result.Property(r => r.Status).HasMaxLength(RaceResult.StatusMaxLength);
            result.HasOne(r => r.Driver).WithMany().HasForeignKey(r => r.DriverId).OnDelete(DeleteBehavior.Restrict);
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

        modelBuilder.Entity<Prediction>(prediction =>
        {
            prediction.HasIndex(p => new { p.UserId, p.RaceId }).IsUnique();
            prediction.HasOne<User>().WithMany().HasForeignKey(p => p.UserId).OnDelete(DeleteBehavior.Cascade);
            prediction.HasOne(p => p.Race).WithMany().HasForeignKey(p => p.RaceId).OnDelete(DeleteBehavior.Restrict);
            prediction.HasOne<Driver>().WithMany().HasForeignKey(p => p.PoleDriverId).OnDelete(DeleteBehavior.Restrict);
            prediction.HasOne<Driver>().WithMany().HasForeignKey(p => p.FirstDriverId).OnDelete(DeleteBehavior.Restrict);
            prediction.HasOne<Driver>().WithMany().HasForeignKey(p => p.SecondDriverId).OnDelete(DeleteBehavior.Restrict);
            prediction.HasOne<Driver>().WithMany().HasForeignKey(p => p.ThirdDriverId).OnDelete(DeleteBehavior.Restrict);
            prediction.HasOne<Driver>().WithMany().HasForeignKey(p => p.FastestLapDriverId).OnDelete(DeleteBehavior.Restrict);
            prediction.HasMany(p => p.Scores).WithOne().HasForeignKey(s => s.PredictionId).OnDelete(DeleteBehavior.Cascade);
        });

        modelBuilder.Entity<PredictionScore>(score =>
        {
            score.HasIndex(s => new { s.PredictionId, s.Rule }).IsUnique();
            score.Property(s => s.Rule).HasConversion<string>().HasMaxLength(PredictionScore.RuleMaxLength);
        });

        modelBuilder.Entity<League>(league =>
        {
            league.HasIndex(l => l.InviteCode).IsUnique();
            league.Property(l => l.Name).HasMaxLength(League.NameMaxLength);
            league.Property(l => l.InviteCode).HasMaxLength(League.InviteCodeLength);
            league.HasMany(l => l.Memberships).WithOne().HasForeignKey(m => m.LeagueId).OnDelete(DeleteBehavior.Cascade);
        });

        modelBuilder.Entity<Membership>(membership =>
        {
            membership.HasIndex(m => new { m.LeagueId, m.UserId }).IsUnique();
            membership.HasOne<User>().WithMany().HasForeignKey(m => m.UserId).OnDelete(DeleteBehavior.Cascade);
        });
    }
}
