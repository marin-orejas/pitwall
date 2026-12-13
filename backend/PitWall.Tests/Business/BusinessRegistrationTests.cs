using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Hosting;
using PitWall.Business;
using PitWall.Business.Races;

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
}
