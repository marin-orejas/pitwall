using System.Net;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.Extensions.Hosting;

namespace PitWall.Tests.Api;

public class OpenApiTests
{
    [Theory]
    [InlineData("Development", "/openapi/v1.json")]
    [InlineData("Development", "/swagger/index.html")]
    [InlineData("Demo", "/openapi/v1.json")]
    [InlineData("Demo", "/swagger/index.html")]
    public async Task IsServedInDevelopmentAndDemo(string environment, string path)
    {
        using var factory = new PitWallHostFactory();
        using var client = factory.WithWebHostBuilder(host => host.UseEnvironment(environment)).CreateClient();

        var response = await client.GetAsync(new Uri(path, UriKind.Relative), TestContext.Current.CancellationToken);

        Assert.Equal(HttpStatusCode.OK, response.StatusCode);
    }

    [Theory]
    [InlineData("/openapi/v1.json")]
    [InlineData("/swagger/index.html")]
    public async Task IsNotServedInProduction(string path)
    {
        using var factory = new PitWallHostFactory().WithTestAuthentication();
        using var client = factory.WithWebHostBuilder(host => host.UseEnvironment(Environments.Production)).CreateClient()
            .Authenticate(TestAuthentication.CreateToken("user-1"));

        var response = await client.GetAsync(new Uri(path, UriKind.Relative), TestContext.Current.CancellationToken);

        Assert.Equal(HttpStatusCode.NotFound, response.StatusCode);
        Assert.Equal("application/problem+json", response.Content.Headers.ContentType?.MediaType);
    }
}
