using PitWall.Data.Entities;

namespace PitWall.Data.Races;

public record SeasonDriver(
    string JolpicaId,
    int? PermanentNumber,
    string? Code,
    string GivenName,
    string FamilyName,
    string Nationality)
{
    internal Driver ToDriver() =>
        new()
        {
            JolpicaId = JolpicaId,
            PermanentNumber = PermanentNumber,
            Code = Code,
            GivenName = GivenName,
            FamilyName = FamilyName,
            Nationality = Nationality,
        };
}
