using Microsoft.Extensions.DependencyInjection;
using PitWall.Business.Leagues;
using PitWall.Business.Predictions;
using PitWall.Business.Races;
using PitWall.Business.Users;

namespace PitWall.Business;

public static class BusinessServiceCollectionExtensions
{
    public static IServiceCollection AddPitWallBusiness(this IServiceCollection services) =>
        services
            .AddScoped<UserService>()
            .AddScoped<CalendarSyncService>()
            .AddScoped<ResultsSyncService>()
            .AddScoped<RaceService>()
            .AddScoped<LockPolicy>()
            .AddScoped<PredictionService>()
            .AddScoped<LeagueService>()
            .AddHostedService<RaceSyncJob>();
}
