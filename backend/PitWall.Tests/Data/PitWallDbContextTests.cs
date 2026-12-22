using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using PitWall.Data;
using PitWall.Data.Entities;
using PitWall.Tests.Api;

namespace PitWall.Tests.Data;

public class PitWallDbContextTests
{
    [Fact]
    public void ResolvesWithNpgsqlProvider()
    {
        using var factory = new PitWallHostFactory();
        using var scope = WithConnectionString(factory, "Host=localhost;Database=pitwall_test").Services.CreateScope();

        var context = scope.ServiceProvider.GetRequiredService<PitWallDbContext>();

        Assert.Equal("Npgsql.EntityFrameworkCore.PostgreSQL", context.Database.ProviderName);
    }

    [Fact]
    public void UserFirebaseUidIsUnique()
    {
        using var factory = new PitWallHostFactory();
        using var scope = WithConnectionString(factory, "Host=localhost;Database=pitwall_test").Services.CreateScope();
        var context = scope.ServiceProvider.GetRequiredService<PitWallDbContext>();

        var index = Assert.Single(context.Model.FindEntityType(typeof(User))!.GetIndexes());

        Assert.True(index.IsUnique);
        Assert.Equal(nameof(User.FirebaseUid), Assert.Single(index.Properties).Name);
    }

    [Theory]
    [InlineData(typeof(Race), new[] { nameof(Race.Season), nameof(Race.CircuitId) })]
    [InlineData(typeof(Session), new[] { nameof(Session.RaceId), nameof(Session.Type) })]
    [InlineData(typeof(RaceResult), new[] { nameof(RaceResult.RaceId), nameof(RaceResult.DriverId) })]
    [InlineData(typeof(Driver), new[] { nameof(Driver.JolpicaId) })]
    [InlineData(typeof(Prediction), new[] { nameof(Prediction.UserId), nameof(Prediction.RaceId) })]
    [InlineData(typeof(PredictionScore), new[] { nameof(PredictionScore.PredictionId), nameof(PredictionScore.Rule) })]
    [InlineData(typeof(League), new[] { nameof(League.InviteCode) })]
    [InlineData(typeof(Membership), new[] { nameof(Membership.LeagueId), nameof(Membership.UserId) })]
    public void EntitiesHaveUniqueNaturalKeys(Type entity, string[] properties)
    {
        using var factory = new PitWallHostFactory();
        using var scope = WithConnectionString(factory, "Host=localhost;Database=pitwall_test").Services.CreateScope();
        var entityType = scope.ServiceProvider.GetRequiredService<PitWallDbContext>().Model.FindEntityType(entity)!;

        var index = entityType.FindIndex(properties.Select(p => entityType.FindProperty(p)!).ToList());

        Assert.NotNull(index);
        Assert.True(index.IsUnique);
    }

    [Theory]
    [InlineData(typeof(Session), nameof(Session.Type))]
    [InlineData(typeof(PredictionScore), nameof(PredictionScore.Rule))]
    public void EnumsAreStoredAsText(Type entity, string property)
    {
        using var factory = new PitWallHostFactory();
        using var scope = WithConnectionString(factory, "Host=localhost;Database=pitwall_test").Services.CreateScope();
        var context = scope.ServiceProvider.GetRequiredService<PitWallDbContext>();

        var type = context.Model.FindEntityType(entity)!.FindProperty(property)!;

        Assert.Equal(typeof(string), type.GetProviderClrType());
    }

    [Theory]
    [InlineData(null)]
    [InlineData("")]
    public void ThrowsWithKeyNameWhenConnectionStringIsMissing(string? connectionString)
    {
        using var factory = new PitWallHostFactory();
        using var scope = WithConnectionString(factory, connectionString).Services.CreateScope();

        var exception = Assert.Throws<InvalidOperationException>(
            () => scope.ServiceProvider.GetRequiredService<PitWallDbContext>().Database.ProviderName);

        Assert.Contains("ConnectionStrings:PitWall", exception.Message, StringComparison.Ordinal);
    }

    private static WebApplicationFactory<Program> WithConnectionString(WebApplicationFactory<Program> factory, string? connectionString) =>
        factory.WithWebHostBuilder(host => host.ConfigureAppConfiguration((_, configuration) =>
            configuration.AddInMemoryCollection(new Dictionary<string, string?> { ["ConnectionStrings:PitWall"] = connectionString })));
}
