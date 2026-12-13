namespace PitWall.Data.Races;

public record SeasonDriver(
    string JolpicaId,
    int? PermanentNumber,
    string? Code,
    string GivenName,
    string FamilyName,
    string Nationality);
