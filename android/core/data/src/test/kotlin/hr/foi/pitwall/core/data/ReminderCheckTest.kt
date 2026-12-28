package hr.foi.pitwall.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import hr.foi.pitwall.core.domain.AuthSession
import hr.foi.pitwall.core.domain.Driver
import hr.foi.pitwall.core.domain.Prediction
import hr.foi.pitwall.core.domain.PredictionRepository
import hr.foi.pitwall.core.domain.RaceRepository
import hr.foi.pitwall.core.domain.RaceSession
import hr.foi.pitwall.core.domain.RaceStatus
import hr.foi.pitwall.core.domain.RaceSummary
import hr.foi.pitwall.core.domain.RaceWeekend
import hr.foi.pitwall.core.domain.ReminderNotifier
import hr.foi.pitwall.core.domain.ReminderOffset
import hr.foi.pitwall.core.domain.ReminderSettings
import hr.foi.pitwall.core.domain.ServerClock
import hr.foi.pitwall.core.domain.SessionType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant

class ReminderCheckTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO)
    private val settings = DataStoreReminderSettingsRepository(
        PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(folder.root, "settings.preferences_pb") },
        ),
    )
    private val session = FakeAuthSession()
    private val races = FakeRaceRepository()
    private val predictions = FakePredictionRepository()
    private val clock = FakeServerClock()
    private val notifier = FakeReminderNotifier()

    private val lasVegasLock = Instant.parse("2026-11-21T04:00:00Z")
    private val lasVegas = weekend(
        id = 21,
        name = "Las Vegas Grand Prix",
        locksAt = lasVegasLock,
        sessions = listOf(
            RaceSession(SessionType.Qualifying, lasVegasLock),
            RaceSession(SessionType.Race, Instant.parse("2026-11-22T04:00:00Z")),
        ),
    )
    private val qatarLock = Instant.parse("2026-11-28T18:00:00Z")
    private val qatar = weekend(id = 22, name = "Qatar Grand Prix", locksAt = qatarLock)

    private val lasVegasReminder = Reminder(21, "Las Vegas Grand Prix", lasVegasLock)

    @After
    fun closeDataStore() = runBlocking {
        scope.coroutineContext.job.cancelAndJoin()
    }

    private fun check() = ReminderCheck(settings, session, races, predictions, clock, notifier)

    private suspend fun enableReminders(offset: ReminderOffset = ReminderOffset.ThreeHours) {
        settings.saveSettings(ReminderSettings(isEnabled = true, offset = offset))
    }

    @Test
    fun doesNothingWhileRemindersAreDisabledByDefault() = runTest {
        races.weekends = listOf(lasVegas, qatar)
        clock.time = Instant.parse("2026-11-21T01:00:00Z")

        val delay = check().run().getOrThrow()

        assertNull(delay)
        assertEquals(emptyList<Reminder>(), notifier.reminders)
    }

    @Test
    fun doesNothingWhenSignedOut() = runTest {
        enableReminders()
        session.signedIn = false
        races.weekends = listOf(lasVegas, qatar)
        clock.time = Instant.parse("2026-11-21T01:00:00Z")

        val delay = check().run().getOrThrow()

        assertNull(delay)
        assertEquals(emptyList<Reminder>(), notifier.reminders)
    }

    @Test
    fun succeedsWhenSignedOutAndTheCalendarIsUnavailable() = runTest {
        enableReminders()
        session.signedIn = false
        races.isCalendarAvailable = false

        val result = check().run()

        assertTrue(result.isSuccess)
        assertNull(result.getOrNull())
    }

    @Test
    fun waitsForLasVegasQualifyingTheDayBeforeTheRace() = runTest {
        enableReminders()
        races.weekends = listOf(lasVegas)
        clock.time = Instant.parse("2026-11-20T12:00:00Z")

        val delay = check().run().getOrThrow()

        assertEquals(Duration.ofHours(13), delay)
        assertEquals(emptyList<Reminder>(), notifier.reminders)
    }

    @Test
    fun waitsForMainQualifyingOnASprintWeekend() = runTest {
        enableReminders(ReminderOffset.OneHour)
        val mainQualifying = Instant.parse("2026-03-14T07:00:00Z")
        races.weekends = listOf(
            weekend(
                id = 2,
                name = "Chinese Grand Prix",
                locksAt = mainQualifying,
                sessions = listOf(
                    RaceSession(SessionType.SprintQualifying, Instant.parse("2026-03-13T07:30:00Z")),
                    RaceSession(SessionType.Sprint, Instant.parse("2026-03-14T03:00:00Z")),
                    RaceSession(SessionType.Qualifying, mainQualifying),
                    RaceSession(SessionType.Race, Instant.parse("2026-03-15T07:00:00Z")),
                ),
            ),
        )
        clock.time = Instant.parse("2026-03-13T07:00:00Z")

        val delay = check().run().getOrThrow()

        assertEquals(Duration.ofHours(23), delay)
        assertEquals(emptyList<Reminder>(), notifier.reminders)
    }

    @Test
    fun waitsOneHourBeforeTheLockWhenThatOffsetIsChosen() = runTest {
        assertDelayFor(ReminderOffset.OneHour, Duration.ofHours(39))
    }

    @Test
    fun waitsThreeHoursBeforeTheLockWhenThatOffsetIsChosen() = runTest {
        assertDelayFor(ReminderOffset.ThreeHours, Duration.ofHours(37))
    }

    @Test
    fun waitsOneDayBeforeTheLockWhenThatOffsetIsChosen() = runTest {
        assertDelayFor(ReminderOffset.OneDay, Duration.ofHours(16))
    }

    private suspend fun assertDelayFor(offset: ReminderOffset, expected: Duration) {
        enableReminders(offset)
        races.weekends = listOf(lasVegas)
        clock.time = Instant.parse("2026-11-19T12:00:00Z")

        val delay = check().run().getOrThrow()

        assertEquals(expected, delay)
    }

    @Test
    fun remindsExactlyAtTheReminderTime() = runTest {
        enableReminders()
        races.weekends = listOf(lasVegas)
        clock.time = Instant.parse("2026-11-21T01:00:00Z")

        val delay = check().run().getOrThrow()

        assertEquals(listOf(lasVegasReminder), notifier.reminders)
        assertNull(delay)
    }

    @Test
    fun remindsLateWhileTheRaceIsStillOpen() = runTest {
        enableReminders()
        races.weekends = listOf(lasVegas)
        clock.time = Instant.parse("2026-11-21T03:59:59Z")

        check().run().getOrThrow()

        assertEquals(listOf(lasVegasReminder), notifier.reminders)
    }

    @Test
    fun waitsForTheNextRaceAfterReminding() = runTest {
        enableReminders()
        races.weekends = listOf(lasVegas, qatar)
        clock.time = Instant.parse("2026-11-21T01:00:00Z")

        val delay = check().run().getOrThrow()

        assertEquals(listOf(lasVegasReminder), notifier.reminders)
        assertEquals(Duration.between(clock.time, Instant.parse("2026-11-28T15:00:00Z")), delay)
    }

    @Test
    fun remindsOnlyOnceForTheSameLock() = runTest {
        enableReminders()
        races.weekends = listOf(lasVegas, qatar)
        clock.time = Instant.parse("2026-11-21T01:00:00Z")
        check().run().getOrThrow()
        clock.time = Instant.parse("2026-11-21T02:00:00Z")

        val delay = check().run().getOrThrow()

        assertEquals(listOf(lasVegasReminder), notifier.reminders)
        assertEquals(Duration.between(clock.time, Instant.parse("2026-11-28T15:00:00Z")), delay)
    }

    @Test
    fun remindsAgainWhenAShorterOffsetIsChosenAfterTheReminder() = runTest {
        enableReminders(ReminderOffset.OneDay)
        races.weekends = listOf(lasVegas)
        clock.time = Instant.parse("2026-11-20T08:00:00Z")
        check().run().getOrThrow()
        enableReminders(ReminderOffset.OneHour)
        val delay = check().run().getOrThrow()
        clock.time = Instant.parse("2026-11-21T03:00:00Z")

        check().run().getOrThrow()

        assertEquals(Duration.ofHours(19), delay)
        assertEquals(listOf(lasVegasReminder, lasVegasReminder), notifier.reminders)
    }

    @Test
    fun doesNotRemindAgainWhenALongerOffsetIsChosenAfterTheReminder() = runTest {
        enableReminders(ReminderOffset.OneHour)
        races.weekends = listOf(lasVegas)
        clock.time = Instant.parse("2026-11-21T03:00:00Z")
        check().run().getOrThrow()
        enableReminders(ReminderOffset.OneDay)

        check().run().getOrThrow()

        assertEquals(listOf(lasVegasReminder), notifier.reminders)
    }

    @Test
    fun remindsOnceThePermissionIsBack() = runTest {
        enableReminders()
        races.weekends = listOf(lasVegas)
        clock.time = Instant.parse("2026-11-21T01:00:00Z")
        notifier.isPermitted = false
        check().run().getOrThrow()
        notifier.isPermitted = true

        check().run().getOrThrow()

        assertEquals(listOf(lasVegasReminder), notifier.reminders)
    }

    @Test
    fun remindsForTheNextRaceWhenItsTimeComes() = runTest {
        enableReminders()
        races.weekends = listOf(lasVegas, qatar)
        clock.time = Instant.parse("2026-11-21T01:00:00Z")
        check().run().getOrThrow()
        clock.time = Instant.parse("2026-11-28T15:00:00Z")

        check().run().getOrThrow()

        assertEquals(listOf(lasVegasReminder, Reminder(22, "Qatar Grand Prix", qatarLock)), notifier.reminders)
    }

    @Test
    fun doesNotRemindWhenThePredictionIsSaved() = runTest {
        enableReminders()
        races.weekends = listOf(lasVegas)
        predictions.predictedRaceIds = setOf(21)
        clock.time = Instant.parse("2026-11-21T01:00:00Z")

        val delay = check().run().getOrThrow()

        assertEquals(emptyList<Reminder>(), notifier.reminders)
        assertNull(delay)
    }

    @Test
    fun waitsForTheFirstRaceWithoutAPrediction() = runTest {
        enableReminders()
        races.weekends = listOf(lasVegas, qatar)
        predictions.predictedRaceIds = setOf(21)
        clock.time = Instant.parse("2026-11-20T15:00:00Z")

        val delay = check().run().getOrThrow()

        assertEquals(Duration.ofDays(8), delay)
    }

    @Test
    fun skipsARaceThatLocksRightNow() = runTest {
        enableReminders()
        races.weekends = listOf(lasVegas, qatar)
        clock.time = lasVegasLock

        val delay = check().run().getOrThrow()

        assertEquals(emptyList<Reminder>(), notifier.reminders)
        assertEquals(Duration.between(lasVegasLock, Instant.parse("2026-11-28T15:00:00Z")), delay)
    }

    @Test
    fun skipsALockedRaceThatIsStillUpcoming() = runTest {
        enableReminders()
        races.weekends = listOf(lasVegas)
        clock.time = Instant.parse("2026-11-21T12:00:00Z")

        val delay = check().run().getOrThrow()

        assertEquals(emptyList<Reminder>(), notifier.reminders)
        assertNull(delay)
    }

    @Test
    fun skipsARaceWithoutALockTime() = runTest {
        enableReminders()
        races.weekends = listOf(lasVegas.copy(predictionLocksAt = null), qatar)
        clock.time = Instant.parse("2026-11-20T15:00:00Z")

        val delay = check().run().getOrThrow()

        assertEquals(emptyList<Reminder>(), notifier.reminders)
        assertEquals(Duration.ofDays(8), delay)
    }

    @Test
    fun skipsACompletedRace() = runTest {
        enableReminders()
        races.weekends = listOf(lasVegas, qatar)
        races.completedIds = setOf(21)
        clock.time = Instant.parse("2026-11-21T01:00:00Z")

        val delay = check().run().getOrThrow()

        assertEquals(emptyList<Reminder>(), notifier.reminders)
        assertEquals(Duration.between(clock.time, Instant.parse("2026-11-28T15:00:00Z")), delay)
    }

    @Test
    fun hasNothingToWaitForWithoutRaces() = runTest {
        enableReminders()

        val result = check().run()

        assertTrue(result.isSuccess)
        assertNull(result.getOrNull())
    }

    @Test
    fun movesTheReminderWhenQualifyingIsPostponed() = runTest {
        assertDelayAfterMove(movedLock = "2026-11-21T06:00:00Z", expected = Duration.ofHours(15))
    }

    @Test
    fun movesTheReminderWhenQualifyingIsBroughtForward() = runTest {
        assertDelayAfterMove(movedLock = "2026-11-21T02:00:00Z", expected = Duration.ofHours(11))
    }

    private suspend fun assertDelayAfterMove(movedLock: String, expected: Duration) {
        enableReminders()
        races.weekends = listOf(lasVegas)
        clock.time = Instant.parse("2026-11-20T12:00:00Z")
        assertEquals(Duration.ofHours(13), check().run().getOrThrow())
        races.weekends = listOf(lasVegas.copy(predictionLocksAt = Instant.parse(movedLock)))

        val delay = check().run().getOrThrow()

        assertEquals(expected, delay)
        assertEquals(emptyList<Reminder>(), notifier.reminders)
    }

    @Test
    fun waitsForTheNewTimeWhenQualifyingIsPostponedAfterTheReminder() = runTest {
        enableReminders()
        races.weekends = listOf(lasVegas)
        clock.time = Instant.parse("2026-11-21T01:00:00Z")
        check().run().getOrThrow()
        races.weekends = listOf(lasVegas.copy(predictionLocksAt = Instant.parse("2026-11-22T00:00:00Z")))
        clock.time = Instant.parse("2026-11-21T02:00:00Z")

        val delay = check().run().getOrThrow()

        assertEquals(Duration.ofHours(19), delay)
        assertEquals(listOf(lasVegasReminder), notifier.reminders)
    }

    @Test
    fun remindsAgainAtTheNewTimeWhenQualifyingIsPostponedAfterTheReminder() = runTest {
        enableReminders()
        races.weekends = listOf(lasVegas)
        clock.time = Instant.parse("2026-11-21T01:00:00Z")
        check().run().getOrThrow()
        val newLock = Instant.parse("2026-11-22T00:00:00Z")
        races.weekends = listOf(lasVegas.copy(predictionLocksAt = newLock))
        clock.time = Instant.parse("2026-11-21T21:00:00Z")

        check().run().getOrThrow()

        assertEquals(
            listOf(lasVegasReminder, Reminder(21, "Las Vegas Grand Prix", newLock)),
            notifier.reminders,
        )
    }

    @Test
    fun failsWithoutTheServerTimeAndRemindsOnTheNextRun() = runTest {
        assertFailsThenReminds(
            breakIt = { clock.isAvailable = false },
            fixIt = { clock.isAvailable = true },
        )
    }

    @Test
    fun failsWithoutTheCalendarAndRemindsOnTheNextRun() = runTest {
        assertFailsThenReminds(
            breakIt = { races.isCalendarAvailable = false },
            fixIt = { races.isCalendarAvailable = true },
        )
    }

    @Test
    fun failsWithoutTheRaceAndRemindsOnTheNextRun() = runTest {
        assertFailsThenReminds(
            breakIt = { races.unavailableIds = setOf(21) },
            fixIt = { races.unavailableIds = emptySet() },
        )
    }

    @Test
    fun failsWithoutThePredictionAndRemindsOnTheNextRun() = runTest {
        assertFailsThenReminds(
            breakIt = { predictions.isAvailable = false },
            fixIt = { predictions.isAvailable = true },
        )
    }

    private suspend fun assertFailsThenReminds(breakIt: () -> Unit, fixIt: () -> Unit) {
        enableReminders()
        races.weekends = listOf(lasVegas)
        clock.time = Instant.parse("2026-11-21T01:00:00Z")
        breakIt()

        val result = check().run()

        assertTrue(result.isFailure)
        assertEquals(emptyList<Reminder>(), notifier.reminders)

        fixIt()
        check().run().getOrThrow()

        assertEquals(listOf(lasVegasReminder), notifier.reminders)
    }

    @Test
    fun doesNotRepeatTheReminderAfterTheNextRaceFails() = runTest {
        enableReminders()
        races.weekends = listOf(lasVegas, qatar)
        races.unavailableIds = setOf(22)
        clock.time = Instant.parse("2026-11-21T01:00:00Z")

        val result = check().run()

        assertTrue(result.isFailure)
        assertEquals(listOf(lasVegasReminder), notifier.reminders)

        races.unavailableIds = emptySet()
        check().run().getOrThrow()

        assertEquals(listOf(lasVegasReminder), notifier.reminders)
    }

    private fun weekend(
        id: Int,
        name: String,
        locksAt: Instant,
        sessions: List<RaceSession> = listOf(RaceSession(SessionType.Qualifying, locksAt)),
    ) = RaceWeekend(
        id = id,
        round = id,
        name = name,
        circuitName = "Circuit",
        locality = "Locality",
        country = "Country",
        predictionLocksAt = locksAt,
        sessions = sessions,
    )

    private data class Reminder(val raceId: Int, val raceName: String, val locksAt: Instant)

    private class FakeReminderNotifier : ReminderNotifier {
        val reminders = mutableListOf<Reminder>()
        var isPermitted = true

        override fun notify(raceId: Int, raceName: String, locksAt: Instant): Boolean {
            if (isPermitted) reminders += Reminder(raceId, raceName, locksAt)
            return isPermitted
        }

        override fun clear() = reminders.clear()
    }

    private class FakeAuthSession : AuthSession {
        var signedIn = true

        override fun isSignedIn() = signedIn

        override suspend fun signOut() {
            signedIn = false
        }
    }

    private class FakeServerClock : ServerClock {
        var time: Instant = Instant.parse("2026-11-20T12:00:00Z")
        var isAvailable = true
        private var isSynced = false

        override suspend fun sync(): Result<Unit> {
            if (!isAvailable) return Result.failure(IOException())
            isSynced = true
            return Result.success(Unit)
        }

        override fun now(): Instant {
            if (!isSynced) error("now() was called before sync()")
            return time
        }
    }

    private class FakeRaceRepository : RaceRepository {
        var weekends = emptyList<RaceWeekend>()
        var completedIds = emptySet<Int>()
        var unavailableIds = emptySet<Int>()
        var isCalendarAvailable = true

        override suspend fun getRaces(): Result<List<RaceSummary>> {
            if (!isCalendarAvailable) return Result.failure(IOException())
            return Result.success(
                weekends.map { weekend ->
                    RaceSummary(
                        id = weekend.id,
                        round = weekend.round,
                        name = weekend.name,
                        locality = weekend.locality,
                        country = weekend.country,
                        raceStartsAt = weekend.sessions.find { it.type == SessionType.Race }?.startsAt,
                        status = if (weekend.id in completedIds) RaceStatus.Completed else RaceStatus.Upcoming,
                    )
                },
            )
        }

        override suspend fun getRace(id: Int): Result<RaceWeekend> {
            if (id in unavailableIds) return Result.failure(IOException())
            return Result.success(weekends.first { it.id == id })
        }
    }

    private class FakePredictionRepository : PredictionRepository {
        var predictedRaceIds = emptySet<Int>()
        var isAvailable = true

        override suspend fun getDrivers(): Result<List<Driver>> = error("Not used by the reminder")

        override suspend fun getPrediction(raceId: Int): Result<Prediction?> {
            if (!isAvailable) return Result.failure(IOException())
            return Result.success(if (raceId in predictedRaceIds) Prediction(1, 1, 2, 3, 1) else null)
        }

        override suspend fun savePrediction(raceId: Int, prediction: Prediction): Result<Unit> =
            error("Not used by the reminder")
    }
}
