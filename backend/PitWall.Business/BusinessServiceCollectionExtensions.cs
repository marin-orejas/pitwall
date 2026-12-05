using Microsoft.Extensions.DependencyInjection;
using PitWall.Business.Users;

namespace PitWall.Business;

public static class BusinessServiceCollectionExtensions
{
    public static IServiceCollection AddPitWallBusiness(this IServiceCollection services) =>
        services.AddScoped<UserService>();
}
