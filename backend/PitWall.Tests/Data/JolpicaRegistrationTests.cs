using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Options;
using PitWall.Data.Jolpica;
using PitWall.Data.Races;
using PitWall.Tests.Api;

namespace PitWall.Tests.Data;

public class JolpicaRegistrationTests
{
    [Fact]
    public void ResolvesJolpicaAsRaceDataProvider()
    {
        using var factory = WithSeason(null);
        using var scope = factory.Services.CreateScope();

        var provider = scope.ServiceProvider.GetRequiredService<IRaceDataProvider>();

        Assert.IsType<JolpicaRaceDataProvider>(provider);
    }

    [Fact]
    public void BindsSeasonFromConfiguration()
    {
        using var factory = WithSeason("2026");

        var options = factory.Services.GetRequiredService<IOptions<JolpicaOptions>>();

        Assert.Equal(2026, options.Value.Season);
    }

    [Fact]
    public void FailsOnStartWhenSeasonIsBeforeFirstSeason()
    {
        using var factory = WithSeason("1900");

        var exception = Assert.Throws<OptionsValidationException>(() => factory.Services);

        Assert.Contains("Jolpica:Season", exception.Message, StringComparison.Ordinal);
    }

    private static WebApplicationFactory<Program> WithSeason(string? season) =>
        new PitWallHostFactory().WithWebHostBuilder(host => host.ConfigureAppConfiguration((_, configuration) =>
            configuration.AddInMemoryCollection(new Dictionary<string, string?>
            {
                ["ConnectionStrings:PitWall"] = "Host=localhost;Database=pitwall_test",
                ["Jolpica:Season"] = season,
            })));
}
