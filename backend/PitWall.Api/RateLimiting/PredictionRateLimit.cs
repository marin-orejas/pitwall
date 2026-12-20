using System.Threading.RateLimiting;
using Microsoft.AspNetCore.RateLimiting;
using PitWall.Api.Authentication;

namespace PitWall.Api.RateLimiting;

public static class PredictionRateLimit
{
    public const string PolicyName = "prediction-writes";
    public const int WritesPerMinute = 30;

    public static IServiceCollection AddPredictionRateLimit(this IServiceCollection services) =>
        services.AddRateLimiter(options =>
        {
            options.RejectionStatusCode = StatusCodes.Status429TooManyRequests;
            options.AddPolicy(PolicyName, context => RateLimitPartition.GetFixedWindowLimiter(
                context.User.GetFirebaseUid() ?? string.Empty,
                _ => new FixedWindowRateLimiterOptions
                {
                    PermitLimit = WritesPerMinute,
                    Window = TimeSpan.FromMinutes(1),
                }));
        });
}
