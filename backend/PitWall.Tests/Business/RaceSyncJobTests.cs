using System.Collections.Concurrent;
using System.Net;
using Microsoft.Data.Sqlite;
using Microsoft.EntityFrameworkCore;
using Microsoft.EntityFrameworkCore.Diagnostics;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Logging;
using Microsoft.Extensions.Logging.Abstractions;
using Microsoft.Extensions.Time.Testing;
using PitWall.Business.Races;
using PitWall.Business.Scoring;
using PitWall.Data;
using PitWall.Data.Entities;
using PitWall.Data.Predictions;
using PitWall.Data.Races;

namespace PitWall.Tests.Business;

public sealed class RaceSyncJobTests : IAsyncDisposable
{
    private static readonly ScheduledRace LasVegas = new(
        2026, "vegas", 21, "Las Vegas Grand Prix", "Las Vegas Strip Street Circuit", "Las Vegas", "USA",
        [
            new ScheduledSession(SessionType.FirstPractice, Utc(2026, 11, 20, 0, 30)),
            new ScheduledSession(SessionType.SecondPractice, Utc(2026, 11, 20, 4, 0)),
            new ScheduledSession(SessionType.ThirdPractice, Utc(2026, 11, 21, 0, 30)),
            new ScheduledSession(SessionType.Qualifying, Utc(2026, 11, 21, 4, 0)),
            new ScheduledSession(SessionType.Race, Utc(2026, 11, 22, 4, 0)),
        ]);

    private static readonly ScheduledRace Qatar = LasVegas with
    {
        CircuitId = "losail",
        Round = 22,
        Name = "Qatar Grand Prix",
        Sessions = [new ScheduledSession(SessionType.Race, Utc(2026, 11, 29, 16, 0))],
    };

    private static readonly ScheduledRace AbuDhabi = LasVegas with
    {
        CircuitId = "yas_marina",
        Round = 23,
        Name = "Abu Dhabi Grand Prix",
        Sessions = [new ScheduledSession(SessionType.Race, Utc(2026, 12, 6, 13, 0))],
    };

    private static readonly SeasonDriver Norris = new("norris", 1, "NOR", "Lando", "Norris", "British");

    private static readonly PublishedResults NorrisWins = new(Norris, [new DriverResult(Norris, 1, "1", "Finished", 1)]);

    private readonly SqliteConnection connection = new("DataSource=:memory:");
    private readonly FakeRaceDataProvider provider = new();
    private readonly TimerCountingTimeProvider clock = new(Utc(2026, 12, 13, 3, 0));
    private readonly SaveCounter saves = new();
    private readonly CapturingLogger<RaceSyncJob> logger = new();
    private readonly ServiceProvider services;
    private readonly RaceSyncJob job;

    public RaceSyncJobTests()
    {
        connection.Open();
        var collection = new ServiceCollection();
        collection.AddDbContext<PitWallDbContext>(options => options.UseSqlite(connection).AddInterceptors(saves));
        collection.AddSingleton<TimeProvider>(clock);
        collection.AddScoped<CalendarRepository>();
        collection.AddScoped<CalendarSyncService>();
        collection.AddSingleton<ILogger<CalendarSyncService>>(NullLogger<CalendarSyncService>.Instance);
        collection.AddScoped<ResultsRepository>();
        collection.AddScoped<ResultsSyncService>();
        collection.AddSingleton<ILogger<ResultsSyncService>>(NullLogger<ResultsSyncService>.Instance);
        collection.AddScoped<ScoreRepository>();
        collection.AddScoped<ScoringService>();
        collection.AddSingleton<ILogger<ScoringService>>(NullLogger<ScoringService>.Instance);
        collection.AddSingleton<IScoringRule, PoleRule>();
        collection.AddSingleton<IScoringRule, PodiumPositionRule>();
        collection.AddSingleton<IScoringRule, PodiumDriverRule>();
        collection.AddSingleton<IScoringRule, FullPodiumRule>();
        collection.AddSingleton<IScoringRule, FastestLapRule>();
        collection.AddSingleton<IRaceDataProvider>(provider);
        services = collection.BuildServiceProvider();
        using (var db = NewContext())
        {
            db.Database.EnsureCreated();
        }

        job = new RaceSyncJob(services.GetRequiredService<IServiceScopeFactory>(), clock, logger);
    }

    public async ValueTask DisposeAsync()
    {
        await StopJobAsync();
        job.Dispose();
        await services.DisposeAsync();
        await connection.DisposeAsync();
    }

    [Fact]
    public async Task SyncsCalendarAndDriversRightAfterStart()
    {
        provider.Races = [LasVegas];
        provider.Drivers = [Norris];

        await job.StartAsync(TestContext.Current.CancellationToken);
        await saves.Count.WaitForAsync(1);
        await StopJobAsync();

        await AssertDatabaseHoldsAsync(LasVegas, Norris);
    }

    [Fact]
    public async Task DoesNotSyncBeforeSyncInterval()
    {
        provider.Races = [LasVegas];
        provider.Drivers = [Norris];
        await job.StartAsync(TestContext.Current.CancellationToken);
        await saves.Count.WaitForAsync(1);
        await clock.Timers.WaitForAsync(1);

        clock.Advance(RaceSyncJob.SyncInterval - TimeSpan.FromHours(1));
        await StopJobAsync();

        Assert.Equal(1, provider.RacesCalls.Count);
        Assert.Equal(1, saves.Count.Count);
    }

    [Fact]
    public async Task SyncsAgainAfterSyncInterval()
    {
        provider.Races = [LasVegas];
        provider.Drivers = [Norris];
        await job.StartAsync(TestContext.Current.CancellationToken);
        await saves.Count.WaitForAsync(1);
        await clock.Timers.WaitForAsync(1);

        clock.Advance(RaceSyncJob.SyncInterval);
        await saves.Count.WaitForAsync(2);
        await StopJobAsync();

        Assert.Equal(2, provider.RacesCalls.Count);
    }

    [Theory]
    [InlineData(1)]
    [InlineData(-30)]
    public async Task SyncsAtTheNextCheckWhenTheTimeIsMovedByADayOrMore(int days)
    {
        provider.Races = [LasVegas];
        provider.Drivers = [Norris];
        await job.StartAsync(TestContext.Current.CancellationToken);
        await saves.Count.WaitForAsync(1);
        await clock.Timers.WaitForAsync(1);

        clock.AdjustTime(clock.GetUtcNow().AddDays(days));
        clock.Advance(RaceSyncJob.CheckInterval);
        await saves.Count.WaitForAsync(2);
        await StopJobAsync();

        Assert.Equal(2, provider.RacesCalls.Count);
    }

    [Theory]
    [InlineData("429")]
    [InlineData("500")]
    [InlineData("timeout")]
    [InlineData("invalid")]
    public async Task LogsErrorAndKeepsRunningWhenFirstSyncFails(string failure)
    {
        provider.Races = [LasVegas];
        provider.Drivers = [Norris];
        var error = JolpicaError(failure);
        provider.RacesError = error;

        await job.StartAsync(TestContext.Current.CancellationToken);
        await logger.Errors.WaitForAsync(1);

        var entry = Assert.Single(logger.Entries, e => e.Level >= LogLevel.Error);
        Assert.Equal(LogLevel.Error, entry.Level);
        Assert.Same(error, entry.Exception);
        Assert.False(job.ExecuteTask!.IsCompleted);
        await StopJobAsync();
        await using var db = NewContext();
        Assert.Equal(0, await db.Races.CountAsync(TestContext.Current.CancellationToken));
        Assert.Equal(0, await db.Drivers.CountAsync(TestContext.Current.CancellationToken));
    }

    [Theory]
    [InlineData("429")]
    [InlineData("500")]
    public async Task KeepsEarlierDataWhenLaterSyncFails(string failure)
    {
        provider.Races = [LasVegas];
        provider.Drivers = [Norris];
        await job.StartAsync(TestContext.Current.CancellationToken);
        await saves.Count.WaitForAsync(1);
        await clock.Timers.WaitForAsync(1);
        provider.Races = [LasVegas with { Name = "Las Vegas Grand Prix 2026" }];
        provider.Drivers = [Norris with { PermanentNumber = 4 }];
        var error = JolpicaError(failure);
        provider.DriversError = error;

        clock.Advance(RaceSyncJob.SyncInterval);
        await logger.Errors.WaitForAsync(1);

        Assert.Same(error, Assert.Single(logger.Entries, e => e.Level == LogLevel.Error).Exception);
        Assert.False(job.ExecuteTask!.IsCompleted);
        await StopJobAsync();
        await AssertDatabaseHoldsAsync(LasVegas, Norris);
    }

    [Theory]
    [InlineData("500")]
    [InlineData("timeout")]
    public async Task SyncsAgainAfterSyncIntervalWhenSyncFailed(string failure)
    {
        provider.Races = [LasVegas];
        provider.Drivers = [Norris];
        provider.RacesError = JolpicaError(failure);
        await job.StartAsync(TestContext.Current.CancellationToken);
        await logger.Errors.WaitForAsync(1);
        await clock.Timers.WaitForAsync(1);
        provider.RacesError = null;

        clock.Advance(RaceSyncJob.SyncInterval);
        await saves.Count.WaitForAsync(1);
        await StopJobAsync();

        await AssertDatabaseHoldsAsync(LasVegas, Norris);
    }

    [Fact]
    public async Task DoesNotRetryFailedSyncBeforeSyncInterval()
    {
        provider.RacesError = JolpicaError("429");
        await job.StartAsync(TestContext.Current.CancellationToken);
        await logger.Errors.WaitForAsync(1);
        await clock.Timers.WaitForAsync(1);

        clock.Advance(RaceSyncJob.SyncInterval - TimeSpan.FromHours(1));
        await StopJobAsync();

        Assert.Equal(1, provider.RacesCalls.Count);
        Assert.Equal(1, logger.Errors.Count);
    }

    [Fact]
    public async Task StopsWithoutErrorLog()
    {
        provider.Races = [LasVegas];
        provider.Drivers = [Norris];
        await job.StartAsync(TestContext.Current.CancellationToken);
        await saves.Count.WaitForAsync(1);
        await clock.Timers.WaitForAsync(1);

        await StopJobAsync();

        Assert.True(job.ExecuteTask!.IsCompleted);
        Assert.False(job.ExecuteTask.IsFaulted);
        Assert.DoesNotContain(logger.Entries, e => e.Level >= LogLevel.Error);
    }

    [Fact]
    public async Task SavesResultsOfDueRaceRightAfterStart()
    {
        provider.Races = [LasVegas];
        provider.Results = NorrisWins;

        await job.StartAsync(TestContext.Current.CancellationToken);
        await saves.Count.WaitForAsync(2);
        await StopJobAsync();

        Assert.Equal([(2026, 21, "vegas")], provider.ResultsRequests);
        Assert.Equal("norris", await ReadPoleAsync("vegas"));
    }

    [Fact]
    public async Task FetchesAtMostOneRacePerCheckAndNoneTwiceOnceSaved()
    {
        provider.Races = [LasVegas, Qatar];
        provider.Results = NorrisWins;
        var calendarSyncsAtRequest = new List<int>();
        provider.OnResultsRequested = () =>
        {
            calendarSyncsAtRequest.Add(provider.RacesCalls.Count);
            MoveToCheckAfter(RaceSyncJob.SyncInterval);
        };

        await job.StartAsync(TestContext.Current.CancellationToken);
        await provider.RacesCalls.WaitForAsync(3);
        await StopJobAsync();

        Assert.Equal([1, 2], calendarSyncsAtRequest);
        Assert.Equal([(2026, 21, "vegas"), (2026, 22, "losail")], provider.ResultsRequests);
    }

    [Theory]
    [InlineData("429")]
    [InlineData("timeout")]
    [InlineData("not published")]
    public async Task RetriesSameRaceOnlyAfterRetryIntervalWhileOtherRacesAreFetched(string outcome)
    {
        provider.Races = [LasVegas, Qatar, AbuDhabi];
        provider.ResultsError = outcome == "not published" ? null : JolpicaError(outcome);

        await job.StartAsync(TestContext.Current.CancellationToken);
        await provider.ResultsCalls.WaitForAsync(1);
        MoveToCheckAfter(RaceSyncJob.CheckInterval);
        await provider.ResultsCalls.WaitForAsync(2);
        MoveToCheckAfter(RaceSyncJob.ResultsRetryInterval - (2 * RaceSyncJob.CheckInterval));
        await provider.ResultsCalls.WaitForAsync(3);
        MoveToCheckAfter(RaceSyncJob.CheckInterval);
        await provider.ResultsCalls.WaitForAsync(4);
        await StopJobAsync();

        Assert.Equal(["vegas", "losail", "yas_marina", "vegas"], provider.ResultsRequests.Select(r => r.CircuitId));
    }

    [Fact]
    public async Task SavesResultsPublishedBeforeTheRetry()
    {
        provider.Races = [LasVegas];
        await job.StartAsync(TestContext.Current.CancellationToken);
        await provider.ResultsCalls.WaitForAsync(1);
        provider.Results = NorrisWins;

        MoveToCheckAfter(RaceSyncJob.ResultsRetryInterval);
        await saves.Count.WaitForAsync(2);
        await StopJobAsync();

        Assert.Equal("norris", await ReadPoleAsync("vegas"));
    }

    [Theory]
    [InlineData("429")]
    [InlineData("timeout")]
    [InlineData("invalid")]
    public async Task LogsErrorAndKeepsRunningWhenResultsCallFails(string failure)
    {
        provider.Races = [LasVegas];
        var error = JolpicaError(failure);
        provider.ResultsError = error;

        await job.StartAsync(TestContext.Current.CancellationToken);
        await logger.Errors.WaitForAsync(1);

        var entry = Assert.Single(logger.Entries, e => e.Level >= LogLevel.Error);
        Assert.Equal(LogLevel.Error, entry.Level);
        Assert.Same(error, entry.Exception);
        Assert.False(job.ExecuteTask!.IsCompleted);
    }

    [Fact]
    public async Task SavesResultsWhenLaterCalendarSyncFails()
    {
        provider.Races = [LasVegas, Qatar];
        provider.Results = NorrisWins;
        await job.StartAsync(TestContext.Current.CancellationToken);
        await saves.Count.WaitForAsync(2);
        provider.RacesError = JolpicaError("500");

        MoveToCheckAfter(RaceSyncJob.SyncInterval);
        await saves.Count.WaitForAsync(3);
        await StopJobAsync();

        Assert.Equal(1, logger.Errors.Count);
        Assert.Equal("norris", await ReadPoleAsync("losail"));
    }

    [Fact]
    public async Task ScoresPredictionInTheSameCheckThatSavesTheResults()
    {
        await AddLasVegasPredictionAsync();
        provider.Races = [LasVegas];
        provider.Results = NorrisWins;

        await job.StartAsync(TestContext.Current.CancellationToken);
        await saves.Count.WaitForAsync(3);
        await StopJobAsync();

        Assert.Equal([3, 5, 0, 0, 2], await ReadPointsAsync());
    }

    [Fact]
    public async Task LogsErrorAndScoresAgainAtTheNextCheckWhenScoringFails()
    {
        await AddLasVegasPredictionAsync();
        provider.Races = [LasVegas];
        provider.Results = NorrisWins;
        await using var db = NewContext();
        await db.Database.ExecuteSqlAsync(
            $"ALTER TABLE PredictionScores RENAME TO UnavailableScores", TestContext.Current.CancellationToken);
        await job.StartAsync(TestContext.Current.CancellationToken);
        await logger.Errors.WaitForAsync(1);
        await db.Database.ExecuteSqlAsync(
            $"ALTER TABLE UnavailableScores RENAME TO PredictionScores", TestContext.Current.CancellationToken);

        clock.Advance(RaceSyncJob.CheckInterval);
        await saves.Count.WaitForAsync(3);
        await StopJobAsync();

        Assert.IsType<SqliteException>(Assert.Single(logger.Entries).Exception);
        Assert.Equal([3, 5, 0, 0, 2], await ReadPointsAsync());
    }

    private async Task<IEnumerable<int>> ReadPointsAsync()
    {
        await using var db = NewContext();
        var scores = await db.PredictionScores.AsNoTracking().ToListAsync(TestContext.Current.CancellationToken);
        return scores.OrderBy(s => s.Rule).Select(s => s.Points);
    }

    private async Task AddLasVegasPredictionAsync()
    {
        var norris = NewDriver("norris");
        var verstappen = NewDriver("max_verstappen");
        var piastri = NewDriver("piastri");
        var user = new User { FirebaseUid = "ana", CreatedAt = Utc(2026, 3, 1, 12, 0) };
        var race = new Race
        {
            Season = LasVegas.Season,
            CircuitId = LasVegas.CircuitId,
            Round = LasVegas.Round,
            Name = LasVegas.Name,
            CircuitName = LasVegas.CircuitName,
            Locality = LasVegas.Locality,
            Country = LasVegas.Country,
        };
        await using var db = NewContext();
        db.AddRange(norris, verstappen, piastri, user, race);
        await db.SaveChangesAsync(TestContext.Current.CancellationToken);
        db.Predictions.Add(new Prediction
        {
            UserId = user.Id,
            RaceId = race.Id,
            PoleDriverId = norris.Id,
            FirstDriverId = norris.Id,
            SecondDriverId = verstappen.Id,
            ThirdDriverId = piastri.Id,
            FastestLapDriverId = norris.Id,
        });
        await db.SaveChangesAsync(TestContext.Current.CancellationToken);
    }

    private static Driver NewDriver(string jolpicaId) =>
        new()
        {
            JolpicaId = jolpicaId,
            GivenName = jolpicaId,
            FamilyName = jolpicaId,
            Nationality = "Test",
            IsActive = true,
        };

    private void MoveToCheckAfter(TimeSpan elapsed)
    {
        clock.AdjustTime(clock.GetUtcNow() + elapsed - RaceSyncJob.CheckInterval);
        clock.Advance(RaceSyncJob.CheckInterval);
    }

    private async Task<string?> ReadPoleAsync(string circuitId)
    {
        await using var db = NewContext();
        return await db.Races.AsNoTracking().Where(r => r.CircuitId == circuitId).Select(r => r.PoleDriver!.JolpicaId)
            .SingleAsync(TestContext.Current.CancellationToken);
    }

    private async Task StopJobAsync()
    {
        using var timeout = new CancellationTokenSource(TimeSpan.FromSeconds(5));
        await job.StopAsync(timeout.Token);
    }

    private PitWallDbContext NewContext() =>
        new(new DbContextOptionsBuilder<PitWallDbContext>().UseSqlite(connection).Options);

    private async Task AssertDatabaseHoldsAsync(ScheduledRace race, SeasonDriver driver)
    {
        await using var db = NewContext();
        var savedRace = Assert.Single(await db.Races.AsNoTracking().Include(r => r.Sessions)
            .ToListAsync(TestContext.Current.CancellationToken));
        Assert.Equal(
            (race.Season, race.Round, race.Name),
            (savedRace.Season, savedRace.Round, savedRace.Name));
        Assert.Equal(
            race.Sessions.OrderBy(s => s.Type),
            savedRace.Sessions.Select(s => new ScheduledSession(s.Type, s.StartsAt)).OrderBy(s => s.Type));
        var savedDriver = Assert.Single(await db.Drivers.AsNoTracking()
            .ToListAsync(TestContext.Current.CancellationToken));
        Assert.Equal(
            driver,
            new SeasonDriver(savedDriver.JolpicaId, savedDriver.PermanentNumber, savedDriver.Code, savedDriver.GivenName, savedDriver.FamilyName, savedDriver.Nationality));
    }

    private static Exception JolpicaError(string failure) => failure switch
    {
        "429" => new HttpRequestException("Jolpica returned 429", null, HttpStatusCode.TooManyRequests),
        "500" => new HttpRequestException("Jolpica returned 500", null, HttpStatusCode.InternalServerError),
        "timeout" => new TaskCanceledException("Jolpica timed out", new TimeoutException()),
        _ => new InvalidDataException("Jolpica response has no races"),
    };

    private static DateTimeOffset Utc(int year, int month, int day, int hour, int minute) =>
        new(year, month, day, hour, minute, 0, TimeSpan.Zero);

    private sealed class TimerCountingTimeProvider(DateTimeOffset start) : FakeTimeProvider(start)
    {
        public EventCounter Timers { get; } = new();

        public override ITimer CreateTimer(TimerCallback callback, object? state, TimeSpan dueTime, TimeSpan period)
        {
            var timer = base.CreateTimer(callback, state, dueTime, period);
            Timers.Increment();
            return timer;
        }
    }

    private sealed class SaveCounter : SaveChangesInterceptor
    {
        public EventCounter Count { get; } = new();

        public override int SavedChanges(SaveChangesCompletedEventData eventData, int result)
        {
            Count.Increment();
            return result;
        }

        public override ValueTask<int> SavedChangesAsync(
            SaveChangesCompletedEventData eventData,
            int result,
            CancellationToken cancellationToken = default)
        {
            Count.Increment();
            return ValueTask.FromResult(result);
        }
    }

    private sealed record LogEntry(LogLevel Level, Exception? Exception);

    private sealed class CapturingLogger<T> : ILogger<T>
    {
        private readonly ConcurrentQueue<LogEntry> entries = new();

        public IReadOnlyCollection<LogEntry> Entries => entries.ToArray();

        public EventCounter Errors { get; } = new();

        public void Log<TState>(
            LogLevel logLevel,
            EventId eventId,
            TState state,
            Exception? exception,
            Func<TState, Exception?, string> formatter)
        {
            entries.Enqueue(new LogEntry(logLevel, exception));
            if (logLevel >= LogLevel.Error)
            {
                Errors.Increment();
            }
        }

        public bool IsEnabled(LogLevel logLevel) => true;

        public IDisposable? BeginScope<TState>(TState state)
            where TState : notnull => null;
    }
}
