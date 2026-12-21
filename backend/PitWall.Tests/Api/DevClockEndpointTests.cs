using System.Net;
using System.Net.Http.Json;
using System.Text.Json;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Hosting;
using PitWall.Api.Demo;

namespace PitWall.Tests.Api;

public sealed class DevClockEndpointTests : IDisposable
{
    private static readonly Uri Clock = new("/api/dev/clock", UriKind.Relative);
    private static readonly Uri Time = new("/api/time", UriKind.Relative);
    private static readonly DateTimeOffset LasVegasQualifying = new(2026, 11, 21, 4, 0, 0, TimeSpan.Zero);

    private readonly PitWallHostFactory factory = new();

    public void Dispose() => factory.Dispose();

    [Fact]
    public void DemoRegistersTheSimulatedTimeProvider()
    {
        using var demo = InEnvironment("Demo");

        Assert.IsType<SimulatedTimeProvider>(demo.Services.GetRequiredService<TimeProvider>());
    }

    [Fact]
    public async Task DemoStartsBeforeTheLasVegasRaceWeekend()
    {
        using var demo = InEnvironment("Demo");
        using var client = demo.CreateClient();

        var time = await GetTimeAsync(client);

        AssertJustAfter(new DateTimeOffset(2026, 11, 20, 12, 0, 0, TimeSpan.Zero), time);
    }

    [Fact]
    public async Task SetsTheTimeReturnedByGetTime()
    {
        using var demo = InEnvironment("Demo");
        using var client = demo.CreateClient().Authenticate(TestAuthentication.CreateToken("user-1"));

        var response = await PostAsync(client, new { utcNow = LasVegasQualifying });

        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
        AssertJustAfter(LasVegasQualifying, await ReadUtcNowAsync(response));
        AssertJustAfter(LasVegasQualifying, await GetTimeAsync(client));
    }

    [Fact]
    public async Task ReturnsTheSimulatedTime()
    {
        using var demo = InEnvironment("Demo");
        using var client = demo.CreateClient().Authenticate(TestAuthentication.CreateToken("user-1"));
        await PostAsync(client, new { utcNow = LasVegasQualifying });

        var response = await GetClockAsync(client);

        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
        AssertJustAfter(LasVegasQualifying, await ReadUtcNowAsync(response));
    }

    [Fact]
    public async Task AdvancesTheSimulatedTime()
    {
        using var demo = InEnvironment("Demo");
        using var client = demo.CreateClient().Authenticate(TestAuthentication.CreateToken("user-1"));
        await PostAsync(client, new { utcNow = LasVegasQualifying });

        var response = await PostAsync(client, new { advanceMinutes = 90 });

        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
        AssertJustAfter(LasVegasQualifying.AddMinutes(90), await GetTimeAsync(client));
    }

    [Theory]
    [InlineData("{}")]
    [InlineData("""{"utcNow":"2026-11-21T04:00:00Z","advanceMinutes":5}""")]
    [InlineData("""{"utcNow":"9999-12-31T23:59:59Z"}""")]
    [InlineData("""{"advanceMinutes":-5}""")]
    [InlineData("""{"advanceMinutes":2147483647}""")]
    [InlineData("""{"utcNow":"tomorrow"}""")]
    public async Task Returns400AndKeepsTheTimeWhenTheRequestIsInvalid(string json)
    {
        using var demo = InEnvironment("Demo");
        using var client = demo.CreateClient().Authenticate(TestAuthentication.CreateToken("user-1"));
        await PostAsync(client, new { utcNow = LasVegasQualifying });
        using var content = new StringContent(json, System.Text.Encoding.UTF8, "application/json");

        var response = await client.PostAsync(Clock, content, TestContext.Current.CancellationToken);

        Assert.Equal(HttpStatusCode.BadRequest, response.StatusCode);
        Assert.Equal("application/problem+json", response.Content.Headers.ContentType?.MediaType);
        AssertJustAfter(LasVegasQualifying, await GetTimeAsync(client));
    }

    [Fact]
    public async Task AcceptsATokenThatIsValidInRealTimeAfterTheSimulatedTimePassesItsExpiry()
    {
        using var demo = InEnvironment("Demo");
        var expires = new DateTime(2090, 1, 1, 0, 0, 0, DateTimeKind.Utc);
        using var client = demo.CreateClient().Authenticate(TestAuthentication.CreateToken("user-1", expires: expires));
        await PostAsync(client, new { utcNow = new DateTimeOffset(2095, 1, 1, 0, 0, 0, TimeSpan.Zero) });

        var response = await PostAsync(client, new { utcNow = LasVegasQualifying });

        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
    }

    [Fact]
    public async Task Returns401WithoutAToken()
    {
        using var demo = InEnvironment("Demo");
        using var client = demo.CreateClient();

        var response = await PostAsync(client, new { utcNow = LasVegasQualifying });

        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }

    [Fact]
    public async Task HidesTheSimulatedTimeWithoutAToken()
    {
        using var demo = InEnvironment("Demo");
        using var client = demo.CreateClient();

        var response = await GetClockAsync(client);

        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
    }

    [Fact]
    public async Task Returns403AndKeepsTheTimeForAnotherUser()
    {
        using var demo = InEnvironment("Demo");
        using var owner = demo.CreateClient().Authenticate(TestAuthentication.CreateToken("user-1"));
        using var other = demo.CreateClient().Authenticate(TestAuthentication.CreateToken("user-2"));
        await PostAsync(owner, new { utcNow = LasVegasQualifying });

        var response = await PostAsync(other, new { utcNow = LasVegasQualifying.AddDays(1) });

        Assert.Equal(HttpStatusCode.Forbidden, response.StatusCode);
        AssertJustAfter(LasVegasQualifying, await GetTimeAsync(owner));
    }

    [Fact]
    public async Task HidesTheSimulatedTimeFromAnotherUser()
    {
        using var demo = InEnvironment("Demo");
        using var client = demo.CreateClient().Authenticate(TestAuthentication.CreateToken("user-2"));

        var response = await GetClockAsync(client);

        Assert.Equal(HttpStatusCode.Forbidden, response.StatusCode);
    }

    [Fact]
    public async Task Returns403WhenNoClockOwnerIsSet()
    {
        using var demo = InEnvironment("Demo", clockOwnerUid: "");
        using var client = demo.CreateClient().Authenticate(TestAuthentication.CreateToken("user-1"));

        var response = await PostAsync(client, new { utcNow = LasVegasQualifying });

        Assert.Equal(HttpStatusCode.Forbidden, response.StatusCode);
    }

    [Theory]
    [InlineData("Production")]
    [InlineData("Development")]
    public async Task Returns404OutsideDemo(string environment)
    {
        using var host = InEnvironment(environment);
        using var client = host.CreateClient().Authenticate(TestAuthentication.CreateToken("user-1"));

        var response = await PostAsync(client, new { utcNow = LasVegasQualifying });

        Assert.Equal(HttpStatusCode.NotFound, response.StatusCode);
        Assert.Same(TimeProvider.System, host.Services.GetRequiredService<TimeProvider>());
        Assert.Null(host.Services.GetService<SimulatedTimeProvider>());
    }

    [Theory]
    [InlineData("Production")]
    [InlineData("Development")]
    public async Task HasNoSimulatedTimeOutsideDemo(string environment)
    {
        using var host = InEnvironment(environment);
        using var client = host.CreateClient().Authenticate(TestAuthentication.CreateToken("user-1"));

        var response = await GetClockAsync(client);

        Assert.Equal(HttpStatusCode.NotFound, response.StatusCode);
    }

    private WebApplicationFactory<Program> InEnvironment(string environment, string clockOwnerUid = "user-1") =>
        factory.WithTestAuthentication().WithWebHostBuilder(host => host
            .UseEnvironment(environment)
            .UseSetting("Demo:ClockOwnerUid", clockOwnerUid));

    private static Task<HttpResponseMessage> PostAsync(HttpClient client, object request) =>
        client.PostAsJsonAsync(Clock, request, TestContext.Current.CancellationToken);

    private static Task<HttpResponseMessage> GetClockAsync(HttpClient client) =>
        client.GetAsync(Clock, TestContext.Current.CancellationToken);

    private static async Task<DateTimeOffset> GetTimeAsync(HttpClient client) =>
        await ReadUtcNowAsync(await client.GetAsync(Time, TestContext.Current.CancellationToken));

    private static async Task<DateTimeOffset> ReadUtcNowAsync(HttpResponseMessage response)
    {
        var body = await response.Content.ReadFromJsonAsync<JsonElement>(TestContext.Current.CancellationToken);
        return body.GetProperty("utcNow").GetDateTimeOffset();
    }

    private static void AssertJustAfter(DateTimeOffset expected, DateTimeOffset actual) =>
        Assert.InRange(actual, expected, expected.AddMinutes(1));
}
