namespace PitWall.Data.Entities;

public class League
{
    public const int NameMaxLength = 50;
    public const int InviteCodeLength = 8;

    public int Id { get; set; }

    public required string Name { get; set; }

    public required string InviteCode { get; set; }

    public List<Membership> Memberships { get; set; } = [];
}
