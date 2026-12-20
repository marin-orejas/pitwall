using System.Net;
using System.Net.Http.Json;
using System.Text.Json;
using Microsoft.EntityFrameworkCore;

namespace PitWall.Tests.Api;

public class MeEndpointTests
{
    private static readonly Uri Me = new("/api/me", UriKind.Relative);

    [Fact]
    public async Task CreatesUserOnFirstCall()
    {
        using var factory = new PitWallApiFactory();
        using var client = factory.CreateClient()
            .Authenticate(TestAuthentication.CreateToken("firebase-uid-1", "ana@example.com", "Ana"));

        var response = await client.GetAsync(Me, TestContext.Current.CancellationToken);

        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
        var body = await response.Content.ReadFromJsonAsync<JsonElement>(TestContext.Current.CancellationToken);
        Assert.Equal("ana@example.com", body.GetProperty("email").GetString());
        Assert.Equal("Ana", body.GetProperty("displayName").GetString());
        Assert.Equal("2026-11-22T04:00:00+00:00", body.GetProperty("createdAt").GetString());
        var user = await factory.QueryAsync(db => db.Users.SingleAsync(TestContext.Current.CancellationToken));
        Assert.Equal("firebase-uid-1", user.FirebaseUid);
        Assert.Equal(user.Id, body.GetProperty("id").GetInt32());
    }

    [Fact]
    public async Task ReturnsSameProfileOnSecondCall()
    {
        using var factory = new PitWallApiFactory();
        using var client = factory.CreateClient()
            .Authenticate(TestAuthentication.CreateToken("firebase-uid-1", "ana@example.com", "Ana"));
        var first = await client.GetStringAsync(Me, TestContext.Current.CancellationToken);
        factory.Clock.Advance(TimeSpan.FromDays(1));

        var second = await client.GetStringAsync(Me, TestContext.Current.CancellationToken);

        Assert.Equal(first, second);
        Assert.Equal(1, await factory.QueryAsync(db => db.Users.CountAsync(TestContext.Current.CancellationToken)));
    }

    [Fact]
    public async Task ShortensDisplayNameLongerThanColumn()
    {
        using var factory = new PitWallApiFactory();
        using var client = factory.CreateClient()
            .Authenticate(TestAuthentication.CreateToken("firebase-uid-1", name: new string('a', 300)));

        var body = await client.GetFromJsonAsync<JsonElement>(Me, TestContext.Current.CancellationToken);

        Assert.Equal(new string('a', 256), body.GetProperty("displayName").GetString());
    }

    [Theory]
    [InlineData("  Ana\u0000\n ", "Ana")]
    [InlineData(" \t ", null)]
    public async Task CleansDisplayNameFromToken(string name, string? expected)
    {
        using var factory = new PitWallApiFactory();
        using var client = factory.CreateClient()
            .Authenticate(TestAuthentication.CreateToken("firebase-uid-1", name: name));

        var body = await client.GetFromJsonAsync<JsonElement>(Me, TestContext.Current.CancellationToken);

        Assert.Equal(expected, body.GetProperty("displayName").GetString());
    }

    [Fact]
    public async Task DropsEmailLongerThanColumn()
    {
        using var factory = new PitWallApiFactory();
        using var client = factory.CreateClient()
            .Authenticate(TestAuthentication.CreateToken("firebase-uid-1", email: new string('a', 320) + "@example.com"));

        var body = await client.GetFromJsonAsync<JsonElement>(Me, TestContext.Current.CancellationToken);

        Assert.Equal(JsonValueKind.Null, body.GetProperty("email").ValueKind);
    }

    [Fact]
    public async Task Returns401WithoutToken()
    {
        using var factory = new PitWallApiFactory();
        using var client = factory.CreateClient();

        var response = await client.GetAsync(Me, TestContext.Current.CancellationToken);

        await AssertUnauthorizedAndNoUser(factory, response);
    }

    [Fact]
    public async Task Returns401WhenTokenIsExpired()
    {
        using var factory = new PitWallApiFactory();
        using var client = factory.CreateClient().Authenticate(
            TestAuthentication.CreateToken("firebase-uid-1", expires: TestAuthentication.IssuedAt.AddHours(1)));

        var response = await client.GetAsync(Me, TestContext.Current.CancellationToken);

        await AssertUnauthorizedAndNoUser(factory, response);
    }

    [Fact]
    public async Task Returns401WhenSignatureIsInvalid()
    {
        using var factory = new PitWallApiFactory();
        using var client = factory.CreateClient().Authenticate(
            TestAuthentication.CreateToken("firebase-uid-1", key: TestAuthentication.NewSigningKey()));

        var response = await client.GetAsync(Me, TestContext.Current.CancellationToken);

        await AssertUnauthorizedAndNoUser(factory, response);
    }

    [Fact]
    public async Task Returns401WhenAudienceIsAnotherProject()
    {
        using var factory = new PitWallApiFactory();
        using var client = factory.CreateClient().Authenticate(
            TestAuthentication.CreateToken("firebase-uid-1", audience: "another-project"));

        var response = await client.GetAsync(Me, TestContext.Current.CancellationToken);

        await AssertUnauthorizedAndNoUser(factory, response);
    }

    [Fact]
    public async Task Returns401WhenTokenHasNoSubject()
    {
        using var factory = new PitWallApiFactory();
        using var client = factory.CreateClient().Authenticate(TestAuthentication.CreateToken(uid: null));

        var response = await client.GetAsync(Me, TestContext.Current.CancellationToken);

        await AssertUnauthorizedAndNoUser(factory, response);
    }

    [Fact]
    public async Task Returns401WhenTokenIsMalformed()
    {
        using var factory = new PitWallApiFactory();
        using var client = factory.CreateClient().Authenticate("not-a-token");

        var response = await client.GetAsync(Me, TestContext.Current.CancellationToken);

        await AssertUnauthorizedAndNoUser(factory, response);
    }

    private static async Task AssertUnauthorizedAndNoUser(PitWallApiFactory factory, HttpResponseMessage response)
    {
        Assert.Equal(HttpStatusCode.Unauthorized, response.StatusCode);
        Assert.False(await factory.QueryAsync(db => db.Users.AnyAsync(TestContext.Current.CancellationToken)));
    }
}
