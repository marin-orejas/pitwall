using Microsoft.EntityFrameworkCore;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Options;
using PitWall.Data.Jolpica;
using PitWall.Data.Leagues;
using PitWall.Data.Predictions;
using PitWall.Data.Races;
using PitWall.Data.Users;

namespace PitWall.Data;

public static class DataServiceCollectionExtensions
{
    private const int FirstSeason = 1950;

    public static IServiceCollection AddPitWallData(this IServiceCollection services)
    {
        services
            .AddDbContext<PitWallDbContext>((provider, options) =>
                options.UseNpgsql(provider.GetRequiredService<IOptions<DatabaseOptions>>().Value.PitWall))
            .AddScoped<UserRepository>()
            .AddScoped<CalendarRepository>()
            .AddScoped<ResultsRepository>()
            .AddScoped<RaceRepository>()
            .AddScoped<DriverRepository>()
            .AddScoped<PredictionRepository>()
            .AddScoped<ScoreRepository>()
            .AddScoped<LeagueRepository>()
            .AddHostedService<DatabaseMigrator>();

        services.AddOptions<DatabaseOptions>()
            .BindConfiguration(DatabaseOptions.SectionName)
            .Validate(options => !string.IsNullOrWhiteSpace(options.PitWall),
                "The connection string 'ConnectionStrings:PitWall' is not set. Set it with dotnet user-secrets or the environment variable ConnectionStrings__PitWall.")
            .ValidateOnStart();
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
}
