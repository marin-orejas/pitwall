using System.Security.Cryptography;
using PitWall.Data.Entities;
using PitWall.Data.Leagues;

namespace PitWall.Business.Leagues;

public class LeagueService(LeagueRepository leagues)
{
    public const string InviteCodeAlphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    public async Task<IReadOnlyList<LeagueSummary>> GetForUserAsync(int userId, CancellationToken cancellationToken)
    {
        var found = await leagues.GetForUserAsync(userId, cancellationToken);
        return found.Select(ToSummary).ToList();
    }

    public async Task<LeagueSummary> CreateAsync(int userId, string name, CancellationToken cancellationToken)
    {
        string inviteCode;
        do
        {
            inviteCode = RandomNumberGenerator.GetString(InviteCodeAlphabet, League.InviteCodeLength);
        }
        while (await leagues.InviteCodeExistsAsync(inviteCode, cancellationToken));

        var league = new League
        {
            Name = name.Trim(),
            InviteCode = inviteCode,
            Memberships = [new Membership { UserId = userId }],
        };
        await leagues.AddAsync(league, cancellationToken);
        return ToSummary(league);
    }

    public async Task<JoinLeagueResult> JoinAsync(int userId, string inviteCode, CancellationToken cancellationToken)
    {
        var league = await leagues.FindByInviteCodeAsync(inviteCode.ToUpperInvariant(), cancellationToken);
        if (league is null)
        {
            return new JoinLeagueResult(JoinLeagueStatus.LeagueNotFound);
        }

        if (await leagues.IsMemberAsync(league.Id, userId, cancellationToken))
        {
            return new JoinLeagueResult(JoinLeagueStatus.AlreadyMember);
        }

        await leagues.AddMemberAsync(new Membership { LeagueId = league.Id, UserId = userId }, cancellationToken);
        return new JoinLeagueResult(JoinLeagueStatus.Joined, ToSummary(league));
    }

    public async Task<LeagueStandings?> GetStandingsAsync(int userId, int leagueId, CancellationToken cancellationToken)
    {
        var league = await leagues.FindForMemberAsync(leagueId, userId, cancellationToken);
        if (league is null)
        {
            return null;
        }

        var members = await leagues.GetMemberPointsAsync(leagueId, raceId: null, cancellationToken);
        var standings = members
            .Select(member => new Standing(
                member.UserId,
                member.DisplayName,
                Position: 1 + members.Count(other => other.Points > member.Points),
                member.Points,
                IsCurrentUser: member.UserId == userId))
            .ToList();
        return new LeagueStandings(league.Name, members.Any(member => member.HasScores), standings);
    }

    private static LeagueSummary ToSummary(League league) => new(league.Id, league.Name, league.InviteCode);
}
