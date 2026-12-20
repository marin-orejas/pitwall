using System.Runtime.CompilerServices;

namespace PitWall.Tests.Api;

internal static class TestHostSettings
{
    // Every test host would otherwise hold inotify watches and exhaust the per-user limit.
    [ModuleInitializer]
    internal static void DisableConfigurationReload() =>
        Environment.SetEnvironmentVariable("DOTNET_hostBuilder__reloadConfigOnChange", "false");
}
