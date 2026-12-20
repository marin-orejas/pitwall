using System.ComponentModel.DataAnnotations;
using PitWall.Data.Entities;

namespace PitWall.Api.Contracts;

public record CreateLeagueRequest([Required, StringLength(League.NameMaxLength)] string? Name);

public record LeagueResponse(int Id, string Name, string InviteCode);
