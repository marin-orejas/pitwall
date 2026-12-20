using System.ComponentModel.DataAnnotations;
using PitWall.Data.Entities;

namespace PitWall.Api.Contracts;

public record CreateLeagueRequest(
    [Required, StringLength(League.NameMaxLength), RegularExpression(@"\P{Cc}*")] string? Name);

public record JoinLeagueRequest(
    [Required, StringLength(League.InviteCodeLength), RegularExpression(@"\P{Cc}*")] string? InviteCode);

public record LeagueResponse(int Id, string Name, string InviteCode);

public record LeagueStandingsResponse(string LeagueName, bool HasScores, IReadOnlyList<StandingResponse> Standings);

public record StandingResponse(int UserId, string? DisplayName, int Position, int Points, bool IsCurrentUser);
