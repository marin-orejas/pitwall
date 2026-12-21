namespace PitWall.Business.Leagues;

public enum JoinLeagueStatus
{
    Joined,
    LeagueNotFound,
    AlreadyMember,
}

public record JoinLeagueResult(JoinLeagueStatus Status, LeagueSummary? League = null);
