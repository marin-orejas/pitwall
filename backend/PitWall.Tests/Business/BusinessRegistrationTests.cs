using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Hosting;
using PitWall.Business;
using PitWall.Business.Races;
using PitWall.Business.Scoring;
using PitWall.Data.Entities;

namespace PitWall.Tests.Business;

public class BusinessRegistrationTests
{
    [Fact]
    public void RegistersRaceSyncJobAsHostedService()
    {
        var services = new ServiceCollection();

        services.AddPitWallBusiness();

        Assert.Contains(services, service =>
            service.ServiceType == typeof(IHostedService) && service.ImplementationType == typeof(RaceSyncJob));
    }

    [Fact]
    public void RegistersScoringService()
    {
        var services = new ServiceCollection();

        services.AddPitWallBusiness();

        Assert.Contains(services, service => service.ServiceType == typeof(ScoringService));
    }

    [Fact]
    public void RegistersOneScoringRuleOfEachKind()
    {
        using var services = new ServiceCollection().AddPitWallBusiness().BuildServiceProvider();
        using var scope = services.CreateScope();

        var rules = scope.ServiceProvider.GetServices<IScoringRule>().OrderBy(r => r.Rule).ToList();

        Assert.Equal(Enum.GetValues<ScoringRule>(), rules.Select(r => r.Rule));
        Assert.Equal(
            [typeof(PoleRule), typeof(PodiumPositionRule), typeof(PodiumDriverRule), typeof(FullPodiumRule), typeof(FastestLapRule)],
            rules.Select(r => r.GetType()));
    }
}
