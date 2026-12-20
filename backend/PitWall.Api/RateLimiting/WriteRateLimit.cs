using System.Threading.RateLimiting;
using Microsoft.AspNetCore.RateLimiting;
using PitWall.Api.Authentication;

namespace PitWall.Api.RateLimiting;

public static class WriteRateLimit
{
    public const string PolicyName = "writes";
    public const int WritesPerMinute = 30;

    public static IServiceCollection AddWriteRateLimit(this IServiceCollection services) =>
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
