using Microsoft.AspNetCore.Http.HttpResults;
using Microsoft.Extensions.Options;
using PitWall.Api.Authentication;
using PitWall.Api.Contracts;

namespace PitWall.Api.Demo;

public static class DevClockEndpoint
{
    private const int FirstYear = 2000;
    private const int LastYear = 2100;

    public static void MapDevClock(this IEndpointRouteBuilder endpoints)
    {
        var ownerUid = endpoints.ServiceProvider.GetRequiredService<IOptions<DemoOptions>>().Value.ClockOwnerUid;
        var clock = endpoints.MapGroup("/api/dev/clock")
            .WithTags("DevClock")
            .RequireAuthorization(policy => policy
                .RequireAuthenticatedUser()
                .RequireAssertion(context =>
                    !string.IsNullOrEmpty(ownerUid) && context.User.GetFirebaseUid() == ownerUid));
        clock.MapGet("", GetClock);
        clock.MapPost("", MoveClock);
    }

    private static ServerTimeResponse GetClock(SimulatedTimeProvider clock) => new(clock.GetUtcNow());

    private static Results<Ok<ServerTimeResponse>, ValidationProblem> MoveClock(
        ClockRequest request,
        SimulatedTimeProvider clock)
    {
        if (request.UtcNow is null == request.AdvanceMinutes is null)
        {
            return Invalid(nameof(request.UtcNow), "Send either utcNow or advanceMinutes.");
        }

        if (request.AdvanceMinutes < 0)
        {
            return Invalid(nameof(request.AdvanceMinutes), "Send utcNow to move the time back.");
        }

        var target = request.UtcNow ?? clock.GetUtcNow().AddMinutes(request.AdvanceMinutes.GetValueOrDefault());
        if (target.Year is < FirstYear or > LastYear)
        {
            return Invalid(
                request.UtcNow is null ? nameof(request.AdvanceMinutes) : nameof(request.UtcNow),
                $"The simulated time must be between the years {FirstYear} and {LastYear}.");
        }

        clock.SetUtcNow(target);
        return TypedResults.Ok(new ServerTimeResponse(clock.GetUtcNow()));
    }

    private static ValidationProblem Invalid(string field, string message) =>
        TypedResults.ValidationProblem(new Dictionary<string, string[]> { [field] = [message] });
}
