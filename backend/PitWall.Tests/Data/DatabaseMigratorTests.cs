using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.AspNetCore.TestHost;
using Microsoft.Data.Sqlite;
using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Diagnostics;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.DependencyInjection.Extensions;
using Microsoft.Extensions.Hosting;
using PitWall.Business.Races;
using PitWall.Data;
using PitWall.Tests.Api;

namespace PitWall.Tests.Data;

public class DatabaseMigratorTests
{
    [Fact]
    public async Task AppliesAllMigrationsOnStart()
    {
        await using var connection = new SqliteConnection("DataSource=:memory:");
        await connection.OpenAsync(TestContext.Current.CancellationToken);
        await using var services = new ServiceCollection()
            .AddDbContext<PitWallDbContext>(options => options
                .UseSqlite(connection)
                .ConfigureWarnings(warnings => warnings.Ignore(RelationalEventId.PendingModelChangesWarning)))
            .BuildServiceProvider();
        var migrator = new DatabaseMigrator(services.GetRequiredService<IServiceScopeFactory>());

        await migrator.StartAsync(TestContext.Current.CancellationToken);

        using var scope = services.CreateScope();
        var database = scope.ServiceProvider.GetRequiredService<PitWallDbContext>().Database;
        Assert.NotEmpty(database.GetMigrations());
        Assert.Equal(database.GetMigrations(), await database.GetAppliedMigrationsAsync(TestContext.Current.CancellationToken));
    }

    [Fact]
    public void RunsBeforeRaceSyncJob()
    {
        var hostedServices = new List<Type?>();
        using var factory = new WebApplicationFactory<Program>();
        using var host = factory.WithWebHostBuilder(builder => builder
            .UseSetting("ConnectionStrings:PitWall", "Host=localhost;Database=pitwall_test")
            .ConfigureTestServices(services =>
            {
                hostedServices.AddRange(services
                    .Where(service => service.ServiceType == typeof(IHostedService))
                    .Select(service => service.ImplementationType));
                services.RemoveAll<IHostedService>();
            }));

        _ = host.Services;

        var migrator = hostedServices.IndexOf(typeof(DatabaseMigrator));
        Assert.InRange(migrator, 0, hostedServices.IndexOf(typeof(RaceSyncJob)) - 1);
    }

    [Fact]
    public void ModelHasNoChangesWithoutAMigration()
    {
        using var factory = new PitWallHostFactory();
        using var scope = factory.Services.CreateScope();

        var database = scope.ServiceProvider.GetRequiredService<PitWallDbContext>().Database;

        Assert.False(database.HasPendingModelChanges());
    }
}
