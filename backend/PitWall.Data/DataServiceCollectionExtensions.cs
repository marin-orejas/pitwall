using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;
using PitWall.Data.Jolpica;
using PitWall.Data.Leagues;
using PitWall.Data.Predictions;
using PitWall.Data.Races;
using PitWall.Data.Users;

namespace PitWall.Data;

public static class DataServiceCollectionExtensions
{
    private const string ConnectionStringName = "PitWall";
    private const int FirstSeason = 1950;

    public static IServiceCollection AddPitWallData(this IServiceCollection services)
    {
        services
            .AddDbContext<PitWallDbContext>((provider, options) =>
                options.UseNpgsql(GetConnectionString(provider.GetRequiredService<IConfiguration>())))
            .AddScoped<UserRepository>()
            .AddScoped<CalendarRepository>()
            .AddScoped<ResultsRepository>()
            .AddScoped<RaceRepository>()
            .AddScoped<DriverRepository>()
            .AddScoped<PredictionRepository>()
            .AddScoped<ScoreRepository>()
            .AddScoped<LeagueRepository>();

        services.AddOptions<JolpicaOptions>()
            .BindConfiguration(JolpicaOptions.SectionName)
            .Validate(options => options.Season is null or >= FirstSeason, $"Jolpica:Season must be a year from {FirstSeason}.")
            .ValidateOnStart();
        services.AddHttpClient<IRaceDataProvider, JolpicaRaceDataProvider>(client =>
        {
            client.BaseAddress = JolpicaRaceDataProvider.BaseAddress;
            client.Timeout = TimeSpan.FromSeconds(30);
        });

        return services;
    }

    private static string GetConnectionString(IConfiguration configuration)
    {
        var connectionString = configuration.GetConnectionString(ConnectionStringName);
        if (string.IsNullOrWhiteSpace(connectionString))
        {
            throw new InvalidOperationException(
                $"The connection string 'ConnectionStrings:{ConnectionStringName}' is not set. In development, set it with dotnet user-secrets.");
        }

        return connectionString;
    }
}
