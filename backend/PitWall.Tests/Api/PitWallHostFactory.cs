using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.AspNetCore.TestHost;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Hosting;
using PitWall.Business.Races;
using PitWall.Data;

namespace PitWall.Tests.Api;

public class PitWallHostFactory : WebApplicationFactory<Program>
{
    public const string ConnectionString = "Host=localhost;Database=pitwall_test";

    protected override void ConfigureWebHost(IWebHostBuilder builder) =>
        builder
            .UseSetting("ConnectionStrings:PitWall", ConnectionString)
            .ConfigureTestServices(services =>
            {
                RemoveHostedService<DatabaseMigrator>(services);
                RemoveHostedService<RaceSyncJob>(services);
            });

    private static void RemoveHostedService<T>(IServiceCollection services) =>
        services.Remove(services.Single(service =>
            service.ServiceType == typeof(IHostedService) && service.ImplementationType == typeof(T)));
}
