using Microsoft.EntityFrameworkCore;
using PitWall.Data.Entities;

namespace PitWall.Data.Leagues;

public class LeagueRepository(PitWallDbContext db)
{
    public const int MaxListedLeagues = 100;
    public const int MaxListedMembers = 100;

    public Task<List<League>> GetForUserAsync(int userId, CancellationToken cancellationToken) =>
        db.Leagues.AsNoTracking()
            .Where(l => l.Memberships.Any(m => m.UserId == userId))
            .OrderBy(l => l.Name)
            .ThenBy(l => l.Id)
            .Take(MaxListedLeagues)
            .ToListAsync(cancellationToken);

    public Task<bool> InviteCodeExistsAsync(string inviteCode, CancellationToken cancellationToken) =>
        db.Leagues.AnyAsync(l => l.InviteCode == inviteCode, cancellationToken);

    public Task<League?> FindByInviteCodeAsync(string inviteCode, CancellationToken cancellationToken) =>
        db.Leagues.AsNoTracking().SingleOrDefaultAsync(l => l.InviteCode == inviteCode, cancellationToken);

    public Task<bool> IsMemberAsync(int leagueId, int userId, CancellationToken cancellationToken) =>
        db.Memberships.AnyAsync(m => m.LeagueId == leagueId && m.UserId == userId, cancellationToken);

    public Task<League?> FindForMemberAsync(int leagueId, int userId, CancellationToken cancellationToken) =>
        db.Leagues.AsNoTracking().SingleOrDefaultAsync(
            l => l.Id == leagueId && l.Memberships.Any(m => m.UserId == userId), cancellationToken);

    public Task<List<MemberPoints>> GetMemberPointsAsync(int leagueId, int? raceId, CancellationToken cancellationToken) =>
        db.Users
            .Where(u => db.Memberships.Any(m => m.LeagueId == leagueId && m.UserId == u.Id))
            .Select(u => new
            {
                u.Id,
                u.DisplayName,
                Points = db.Predictions
                    .Where(p => p.UserId == u.Id && (raceId == null || p.RaceId == raceId))
                    .SelectMany(p => p.Scores)
                    .Sum(s => s.Points),
                HasScores = db.Predictions.Any(
                    p => p.UserId == u.Id && (raceId == null || p.RaceId == raceId) && p.Scores.Any()),
            })
            .OrderByDescending(u => u.Points)
            .ThenBy(u => u.Id)
            .Take(MaxListedMembers)
            .Select(u => new MemberPoints(u.Id, u.DisplayName, u.Points, u.HasScores))
            .ToListAsync(cancellationToken);

    public async Task AddAsync(League league, CancellationToken cancellationToken)
    {
        db.Leagues.Add(league);
        await db.SaveChangesAsync(cancellationToken);
    }

    public async Task AddMemberAsync(Membership membership, CancellationToken cancellationToken)
    {
        db.Memberships.Add(membership);
        await db.SaveChangesAsync(cancellationToken);
    }
}
