package hr.foi.pitwall.core.data

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import hr.foi.pitwall.core.domain.AuthSession
import hr.foi.pitwall.core.domain.Driver
import hr.foi.pitwall.core.domain.Prediction
import hr.foi.pitwall.core.domain.PredictionRepository
import hr.foi.pitwall.core.domain.RaceRepository
import hr.foi.pitwall.core.domain.RaceStatus
import hr.foi.pitwall.core.domain.RaceSummary
import hr.foi.pitwall.core.domain.RaceWeekend
import hr.foi.pitwall.core.domain.ReminderNotifier
import hr.foi.pitwall.core.domain.ReminderSettings
import hr.foi.pitwall.core.domain.ServerClock
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ReminderWorkerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val context = RuntimeEnvironment.getApplication()
    private lateinit var workManager: WorkManager
    private lateinit var scheduler: WorkManagerReminderScheduler
    private val races = FakeRaceRepository()
    private val notifier = FakeReminderNotifier()
    private val dataStoreScope = CoroutineScope(Dispatchers.IO)
    private val settings = DataStoreReminderSettingsRepository(
        PreferenceDataStoreFactory.create(scope = dataStoreScope) { File(folder.root, "settings.preferences_pb") },
    )

    @Before
    fun setUpWorkManager() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
        workManager = WorkManager.getInstance(context)
        scheduler = WorkManagerReminderScheduler(workManager, notifier, settings)
    }

    @After
    fun closeDataStore() = runBlocking {
        dataStoreScope.coroutineContext.job.cancelAndJoin()
    }

    private fun scheduledWork(): List<WorkInfo> =
        workManager.getWorkInfosForUniqueWork(WorkManagerReminderScheduler.WORK_NAME).get()
            .filter { !it.state.isFinished }

    private suspend fun runWorker(): ListenableWorker.Result {
        settings.saveSettings(ReminderSettings(isEnabled = true))
        val check = ReminderCheck(settings, SignedInSession, races, NoPredictions, FixedClock, notifier)
        val worker = TestListenableWorkerBuilder<ReminderWorker>(context)
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker = ReminderWorker(appContext, workerParameters, check, scheduler)
                },
            )
            .build()
        return worker.doWork()
    }

    @Test
    fun checksRemindersOnceANetworkIsAvailable() {
        scheduler.reschedule()

        val work = scheduledWork().single()
        assertEquals(Duration.ZERO.toMillis(), work.initialDelayMillis)
        assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)
    }

    @Test
    fun replacesTheScheduledReminder() {
        scheduler.scheduleNext(Duration.ofHours(13))

        scheduler.reschedule()

        assertEquals(listOf(0L), scheduledWork().map { it.initialDelayMillis })
    }

    @Test
    fun cancelsTheScheduledReminder() {
        scheduler.scheduleNext(Duration.ofHours(13))

        scheduler.cancel()

        assertEquals(emptyList<WorkInfo>(), scheduledWork())
    }

    @Test
    fun leavesNothingOfTheReminderAfterAReset() = runTest {
        scheduler.scheduleNext(Duration.ofHours(13))
        notifier.isShown = true
        settings.saveLastReminder(Instant.parse("2026-11-21T01:00:00Z"))

        scheduler.reset()

        assertEquals(emptyList<WorkInfo>(), scheduledWork())
        assertFalse(notifier.isShown)
        assertNull(settings.getLastReminder().getOrThrow())
    }

    @Test
    fun schedulesTheNextCheckAtTheReminderTime() = runTest {
        val result = runWorker()

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(listOf(Duration.ofHours(13).toMillis()), scheduledWork().map { it.initialDelayMillis })
    }

    @Test
    fun retriesWhenTheCalendarCannotBeLoaded() = runTest {
        races.failure = IOException()

        val result = runWorker()

        assertEquals(ListenableWorker.Result.retry(), result)
        assertEquals(emptyList<WorkInfo>(), scheduledWork())
    }

    private object SignedInSession : AuthSession {
        override fun isSignedIn(): Boolean = true

        override suspend fun signOut() = Unit
    }

    private class FakeRaceRepository : RaceRepository {
        var failure: IOException? = null

        override suspend fun getRaces(): Result<List<RaceSummary>> =
            failure?.let { Result.failure(it) } ?: Result.success(
                listOf(RaceSummary(21, 21, "Las Vegas Grand Prix", "Las Vegas", "USA", null, RaceStatus.Upcoming)),
            )

        override suspend fun getRace(id: Int): Result<RaceWeekend> = Result.success(
            RaceWeekend(
                id = id,
                round = 21,
                name = "Las Vegas Grand Prix",
                circuitName = "Las Vegas Strip Street Circuit",
                locality = "Las Vegas",
                country = "USA",
                predictionLocksAt = Instant.parse("2026-11-21T04:00:00Z"),
                sessions = emptyList(),
            ),
        )
    }

    private object NoPredictions : PredictionRepository {
        override suspend fun getDrivers(): Result<List<Driver>> = Result.success(emptyList())

        override suspend fun getPrediction(raceId: Int): Result<Prediction?> = Result.success(null)

        override suspend fun savePrediction(raceId: Int, prediction: Prediction): Result<Unit> = Result.success(Unit)
    }

    private object FixedClock : ServerClock {
        override suspend fun sync(): Result<Unit> = Result.success(Unit)

        override fun now(): Instant = Instant.parse("2026-11-20T12:00:00Z")
    }

    private class FakeReminderNotifier : ReminderNotifier {
        var isShown = false

        override fun notify(raceId: Int, raceName: String, locksAt: Instant): Boolean {
            isShown = true
            return true
        }

        override fun clear() {
            isShown = false
        }
    }
}
