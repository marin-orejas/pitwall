using Microsoft.Extensions.DependencyInjection;
using PitWall.Business.Leagues;
using PitWall.Business.Predictions;
using PitWall.Business.Races;
using PitWall.Business.Scoring;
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
            .AddScoped<ScoringService>()
            .AddScoped<IScoringRule, PoleRule>()
            .AddScoped<IScoringRule, PodiumPositionRule>()
            .AddScoped<IScoringRule, PodiumDriverRule>()
            .AddScoped<IScoringRule, FullPodiumRule>()
            .AddScoped<IScoringRule, FastestLapRule>()
            .AddScoped<LeagueService>()
            .AddScoped<LeagueRaceService>()
            .AddHostedService<RaceSyncJob>();
}
