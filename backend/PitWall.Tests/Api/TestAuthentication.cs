using System.Net.Http.Headers;
using System.Security.Cryptography;
using Microsoft.AspNetCore.Authentication.JwtBearer;
using Microsoft.AspNetCore.Mvc.Testing;
using Microsoft.AspNetCore.TestHost;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.IdentityModel.JsonWebTokens;
using Microsoft.IdentityModel.Tokens;

namespace PitWall.Tests.Api;

public static class TestAuthentication
{
    public const string ProjectId = "pitwall-3b7b7";
    public const string Issuer = "https://securetoken.google.com/" + ProjectId;

    public static readonly DateTime IssuedAt = new(2020, 1, 1, 0, 0, 0, DateTimeKind.Utc);
    public static readonly DateTime FarFuture = new(2100, 1, 1, 0, 0, 0, DateTimeKind.Utc);

    private static readonly RsaSecurityKey SigningKey = NewSigningKey();

    public static WebApplicationFactory<Program> WithTestAuthentication(this WebApplicationFactory<Program> factory) =>
        factory.WithWebHostBuilder(host => host.ConfigureTestServices(services => services.AddTestAuthentication()));

    public static IServiceCollection AddTestAuthentication(this IServiceCollection services) =>
        services.PostConfigure<JwtBearerOptions>(JwtBearerDefaults.AuthenticationScheme, options =>
        {
            options.Authority = null;
            options.ConfigurationManager = null;
            options.TokenValidationParameters.IssuerSigningKey = SigningKey;
        });

    public static RsaSecurityKey NewSigningKey() => new(RSA.Create(2048));

    public static string CreateToken(
        string? uid,
        string? email = null,
        string? name = null,
        DateTime? expires = null,
        string audience = ProjectId,
        SecurityKey? key = null)
    {
        var claims = new Dictionary<string, object>();
        if (uid is not null)
        {
            claims["sub"] = uid;
        }

        if (email is not null)
        {
            claims["email"] = email;
        }

        if (name is not null)
        {
            claims["name"] = name;
        }

        var descriptor = new SecurityTokenDescriptor
        {
            Issuer = Issuer,
            Audience = audience,
            Claims = claims,
            IssuedAt = IssuedAt,
            NotBefore = IssuedAt,
            Expires = expires ?? FarFuture,
            SigningCredentials = new SigningCredentials(key ?? SigningKey, SecurityAlgorithms.RsaSha256),
        };
        return new JsonWebTokenHandler { SetDefaultTimesOnTokenCreation = false }.CreateToken(descriptor);
    }

    public static HttpClient Authenticate(this HttpClient client, string token)
    {
        client.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", token);
        return client;
    }
}
