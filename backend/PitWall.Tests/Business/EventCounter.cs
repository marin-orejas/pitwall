namespace PitWall.Tests.Business;

public sealed class EventCounter
{
    private static readonly TimeSpan Timeout = TimeSpan.FromSeconds(5);

    private readonly Lock gate = new();
    private readonly List<(int Target, TaskCompletionSource Reached)> waiters = [];
    private int count;

    public int Count
    {
        get
        {
            lock (gate)
            {
                return count;
            }
        }
    }

    public void Increment()
    {
        lock (gate)
        {
            count++;
            foreach (var waiter in waiters.Where(w => w.Target <= count).ToList())
            {
                waiter.Reached.TrySetResult();
                waiters.Remove(waiter);
            }
        }
    }

    public Task WaitForAsync(int target)
    {
        lock (gate)
        {
            if (count >= target)
            {
                return Task.CompletedTask;
            }

            var reached = new TaskCompletionSource(TaskCreationOptions.RunContinuationsAsynchronously);
            waiters.Add((target, reached));
            return reached.Task.WaitAsync(Timeout, TestContext.Current.CancellationToken);
        }
    }
}
