using System.ComponentModel.DataAnnotations;

namespace PitWall.Api.Authentication;

public class FirebaseOptions
{
    public const string SectionName = "Firebase";

    [Required]
    public string ProjectId { get; set; } = string.Empty;
}
