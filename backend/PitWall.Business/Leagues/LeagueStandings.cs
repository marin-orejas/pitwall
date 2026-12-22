namespace PitWall.Business.Leagues;

public record LeagueStandings(string LeagueName, bool HasScores, IReadOnlyList<Standing> Standings);

public record Standing(int UserId, string? DisplayName, int Position, int Points, bool IsCurrentUser);
