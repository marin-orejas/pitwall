using Microsoft.Extensions.Options;

namespace PitWall.Api.Demo;

public sealed class SimulatedTimeProvider : TimeProvider
{
    private long offsetTicks;

    public SimulatedTimeProvider(IOptions<DemoOptions> options) => SetUtcNow(options.Value.StartAt!.Value);

    public override DateTimeOffset GetUtcNow() => base.GetUtcNow().AddTicks(Interlocked.Read(ref offsetTicks));

    public void SetUtcNow(DateTimeOffset utcNow) =>
        Interlocked.Exchange(ref offsetTicks, (utcNow - base.GetUtcNow()).Ticks);
}
