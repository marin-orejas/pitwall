using System.ComponentModel.DataAnnotations;

namespace PitWall.Api.Demo;

public class DemoOptions
{
    public const string SectionName = "Demo";

    [Required]
    public DateTimeOffset? StartAt { get; set; }

    public string? ClockOwnerUid { get; set; }
}
