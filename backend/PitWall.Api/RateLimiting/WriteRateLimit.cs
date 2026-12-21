using System.Threading.RateLimiting;
using Microsoft.AspNetCore.RateLimiting;
using PitWall.Api.Authentication;

namespace PitWall.Api.RateLimiting;

public static class WriteRateLimit
{
    public const string PolicyName = "writes";
    public const int WritesPerMinute = 30;
    public const string JoinPolicyName = "joins";
    public const int JoinsPerMinute = 10;

    public static IServiceCollection AddWriteRateLimit(this IServiceCollection services) =>
        services.AddRateLimiter(options =>
        {
            options.RejectionStatusCode = StatusCodes.Status429TooManyRequests;
            options.AddPolicy(PolicyName, context => PerUser(context, WritesPerMinute));
            options.AddPolicy(JoinPolicyName, context => PerUser(context, JoinsPerMinute));
        });

    private static RateLimitPartition<string> PerUser(HttpContext context, int permitsPerMinute) =>
        RateLimitPartition.GetFixedWindowLimiter(
            context.User.GetFirebaseUid() ?? string.Empty,
            _ => new FixedWindowRateLimiterOptions
            {
                PermitLimit = permitsPerMinute,
                Window = TimeSpan.FromMinutes(1),
            });
}
