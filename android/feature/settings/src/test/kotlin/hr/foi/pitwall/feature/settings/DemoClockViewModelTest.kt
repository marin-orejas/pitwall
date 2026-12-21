package hr.foi.pitwall.feature.settings

import hr.foi.pitwall.core.domain.DemoClock
import hr.foi.pitwall.core.domain.RaceRepository
import hr.foi.pitwall.core.domain.RaceSession
import hr.foi.pitwall.core.domain.RaceStatus
import hr.foi.pitwall.core.domain.RaceSummary
import hr.foi.pitwall.core.domain.RaceWeekend
import hr.foi.pitwall.core.domain.ReminderScheduler
import hr.foi.pitwall.core.domain.ServerClock
import hr.foi.pitwall.core.domain.SessionType
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DemoClockViewModelTest {
    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private class FakeDemoClock(var serverTime: Instant?) : DemoClock {
        var getTimeFailure: IOException? = null
        var getTimeGate: CompletableDeferred<Unit>? = null
        var moveFailure: IOException? = null
        var moveGate: CompletableDeferred<Unit>? = null
        var movedTo: Instant? = null

        override suspend fun getTime(): Result<Instant?> {
            getTimeGate?.await()
            return getTimeFailure?.let { Result.failure(it) } ?: Result.success(serverTime)
        }

        override suspend fun moveTo(time: Instant): Result<Instant> {
            moveGate?.await()
            moveFailure?.let { return Result.failure(it) }
            val timeInResponse = time.plusSeconds(1)
            movedTo = time
            serverTime = timeInResponse
            return Result.success(timeInResponse)
        }
    }

    private class FakeRaceRepository(
        private val completed: RaceWeekend,
        var upcoming: List<RaceWeekend>,
    ) : RaceRepository {
        var racesFailure: IOException? = null
        var raceFailure: IOException? = null

        override suspend fun getRaces(): Result<List<RaceSummary>> {
            racesFailure?.let { return Result.failure(it) }
            return Result.success(
                listOf(summary(completed, RaceStatus.Completed)) + upcoming.map { summary(it, RaceStatus.Upcoming) },
            )
        }

        override suspend fun getRace(id: Int): Result<RaceWeekend> {
            raceFailure?.let { return Result.failure(it) }
            return Result.success((upcoming + completed).first { it.id == id })
        }

        private fun summary(weekend: RaceWeekend, status: RaceStatus) = RaceSummary(
            id = weekend.id,
            round = weekend.round,
            name = weekend.name,
            locality = weekend.locality,
            country = weekend.country,
            raceStartsAt = weekend.sessions.firstOrNull { it.type == SessionType.Race }?.startsAt,
            status = status,
        )
    }

    private class FakeServerClock(private val demoClock: FakeDemoClock) : ServerClock {
        private var syncedTime = checkNotNull(demoClock.serverTime)

        override suspend fun sync(): Result<Unit> {
            yield()
            syncedTime = checkNotNull(demoClock.serverTime)
            return Result.success(Unit)
        }

        override fun now(): Instant = syncedTime
    }

    private class FakeReminderScheduler(private val demoClock: FakeDemoClock) : ReminderScheduler {
        var isAlreadySent = true
        var scheduledAt: Instant? = null

        override fun reschedule() {
            if (!isAlreadySent) scheduledAt = demoClock.serverTime
        }

        override fun cancel() {
            scheduledAt = null
        }

        override suspend fun reset() {
            yield()
            isAlreadySent = false
            cancel()
        }
    }

    private val initialTime = Instant.parse("2026-10-05T10:00:00Z")

    private val azerbaijan = weekend(
        id = 15,
        name = "Azerbaijan Grand Prix",
        SessionType.Qualifying to "2026-09-25T12:00:00Z",
        SessionType.Race to "2026-09-26T11:00:00Z",
    )

    private val singaporeSprint = weekend(
        id = 16,
        name = "Singapore Grand Prix",
        SessionType.SprintQualifying to "2026-10-09T12:30:00Z",
        SessionType.Sprint to "2026-10-10T09:00:00Z",
        SessionType.Qualifying to "2026-10-10T13:00:00Z",
        SessionType.Race to "2026-10-11T12:00:00Z",
    )

    private val lasVegas = weekend(
        id = 20,
        name = "Las Vegas Grand Prix",
        SessionType.Qualifying to "2026-11-21T04:00:00Z",
        SessionType.Race to "2026-11-22T04:00:00Z",
    )

    private val singaporeTargets = mapOf(
        DemoMoment.BeforeQualifying to Instant.parse("2026-10-10T12:00:00Z"),
        DemoMoment.Locked to Instant.parse("2026-10-10T13:01:00Z"),
        DemoMoment.AfterRace to Instant.parse("2026-10-11T15:01:00Z"),
    )

    private fun weekend(id: Int, name: String, vararg sessions: Pair<SessionType, String>) = RaceWeekend(
        id = id,
        round = id,
        name = name,
        circuitName = name,
        locality = name,
        country = name,
        predictionLocksAt = Instant.parse(sessions.first { it.first == SessionType.Qualifying }.second),
        sessions = sessions.map { (type, startsAt) -> RaceSession(type, Instant.parse(startsAt)) },
    )

    private inner class Fixture {
        val demoClock = FakeDemoClock(initialTime)
        val races = FakeRaceRepository(completed = azerbaijan, upcoming = listOf(singaporeSprint, lasVegas))
        val serverClock = FakeServerClock(demoClock)
        val scheduler = FakeReminderScheduler(demoClock)
        val viewModel = DemoClockViewModel(demoClock, races, serverClock, scheduler)
        val state get() = viewModel.uiState.value
    }

    private fun TestScope.refreshedFixture() = Fixture().also {
        it.viewModel.refresh()
        advanceUntilIdle()
    }

    @Test
    fun showsServerTimeOnlyAfterRefresh() = runTest {
        val fixture = Fixture()
        advanceUntilIdle()
        assertEquals(DemoClockUiState.Hidden, fixture.state)

        fixture.viewModel.refresh()
        advanceUntilIdle()

        assertEquals(DemoClockUiState.Visible(initialTime), fixture.state)
    }

    @Test
    fun hidesWhenServerIsNoLongerInDemo() = runTest {
        val fixture = refreshedFixture()
        assertEquals(DemoClockUiState.Visible(initialTime), fixture.state)
        fixture.demoClock.serverTime = null

        fixture.viewModel.refresh()
        advanceUntilIdle()

        assertEquals(DemoClockUiState.Hidden, fixture.state)
    }

    @Test
    fun keepsStateWhenRefreshFails() = runTest {
        val fixture = Fixture()
        fixture.demoClock.getTimeFailure = IOException()
        fixture.viewModel.refresh()
        advanceUntilIdle()
        assertEquals(DemoClockUiState.Hidden, fixture.state)
        fixture.demoClock.getTimeFailure = null
        fixture.viewModel.refresh()
        advanceUntilIdle()
        fixture.demoClock.getTimeFailure = IOException()

        fixture.viewModel.refresh()
        advanceUntilIdle()

        assertEquals(DemoClockUiState.Visible(initialTime), fixture.state)
    }

    @Test
    fun movesToEachMomentOfNextRaceOnSprintWeekend() = runTest {
        DemoMoment.entries.forEach { moment ->
            val target = singaporeTargets.getValue(moment)
            val fixture = refreshedFixture()

            fixture.viewModel.moveTo(moment)
            advanceUntilIdle()

            assertEquals(moment.name, target, fixture.demoClock.movedTo)
            assertEquals(moment.name, DemoClockUiState.Visible(target.plusSeconds(1)), fixture.state)
        }
    }

    @Test
    fun syncsServerClockWithMovedTime() = runTest {
        val fixture = refreshedFixture()

        fixture.viewModel.moveTo(DemoMoment.Locked)
        advanceUntilIdle()

        assertEquals(singaporeTargets.getValue(DemoMoment.Locked).plusSeconds(1), fixture.serverClock.now())
    }

    @Test
    fun schedulesAlreadySentReminderAgainAfterMove() = runTest {
        val fixture = refreshedFixture()

        fixture.viewModel.moveTo(DemoMoment.BeforeQualifying)
        advanceUntilIdle()

        assertEquals(
            singaporeTargets.getValue(DemoMoment.BeforeQualifying).plusSeconds(1),
            fixture.scheduler.scheduledAt,
        )
    }

    @Test
    fun showsFailureWithOldTimeAndKeepsRemindersWhenMoveFails() = runTest {
        val withoutLock = singaporeSprint.copy(predictionLocksAt = null)
        val withoutRace = singaporeSprint.copy(
            sessions = singaporeSprint.sessions.filter { it.type != SessionType.Race },
        )
        val cases = listOf<Triple<String, DemoMoment, (Fixture) -> Unit>>(
            Triple("clock", DemoMoment.Locked) { it.demoClock.moveFailure = IOException() },
            Triple("races", DemoMoment.Locked) { it.races.racesFailure = IOException() },
            Triple("race", DemoMoment.Locked) { it.races.raceFailure = IOException() },
            Triple("no upcoming race", DemoMoment.Locked) { it.races.upcoming = emptyList() },
            Triple("no lock, before", DemoMoment.BeforeQualifying) { it.races.upcoming = listOf(withoutLock) },
            Triple("no lock, locked", DemoMoment.Locked) { it.races.upcoming = listOf(withoutLock) },
            Triple("no race start", DemoMoment.AfterRace) { it.races.upcoming = listOf(withoutRace) },
        )
        cases.forEach { (name, moment, breakFixture) ->
            val fixture = refreshedFixture()
            breakFixture(fixture)

            fixture.viewModel.moveTo(moment)
            advanceUntilIdle()

            assertEquals(name, DemoClockUiState.Visible(initialTime, hasMoveFailed = true), fixture.state)
            assertNull(name, fixture.demoClock.movedTo)
            assertTrue(name, fixture.scheduler.isAlreadySent)
            assertNull(name, fixture.scheduler.scheduledAt)
        }
    }

    @Test
    fun clearsEarlierFailureWhileMovingAndAfterSuccess() = runTest {
        val fixture = refreshedFixture()
        fixture.demoClock.moveFailure = IOException()
        fixture.viewModel.moveTo(DemoMoment.Locked)
        advanceUntilIdle()
        assertEquals(DemoClockUiState.Visible(initialTime, hasMoveFailed = true), fixture.state)
        val gate = CompletableDeferred<Unit>()
        fixture.demoClock.moveFailure = null
        fixture.demoClock.moveGate = gate

        fixture.viewModel.moveTo(DemoMoment.Locked)
        runCurrent()

        assertEquals(DemoClockUiState.Visible(initialTime, isMoving = true), fixture.state)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(
            DemoClockUiState.Visible(singaporeTargets.getValue(DemoMoment.Locked).plusSeconds(1)),
            fixture.state,
        )
    }

    @Test
    fun ignoresMoveWhileHidden() = runTest {
        val fixture = Fixture()

        fixture.viewModel.moveTo(DemoMoment.Locked)
        advanceUntilIdle()

        assertEquals(DemoClockUiState.Hidden, fixture.state)
        assertNull(fixture.demoClock.movedTo)
        fixture.viewModel.refresh()
        advanceUntilIdle()
        assertEquals(DemoClockUiState.Visible(initialTime), fixture.state)
    }

    @Test
    fun ignoresSecondMoveWhileMoving() = runTest {
        val fixture = refreshedFixture()
        val gate = CompletableDeferred<Unit>()
        fixture.demoClock.moveGate = gate
        fixture.viewModel.moveTo(DemoMoment.BeforeQualifying)
        runCurrent()

        fixture.viewModel.moveTo(DemoMoment.AfterRace)
        runCurrent()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(singaporeTargets.getValue(DemoMoment.BeforeQualifying), fixture.demoClock.movedTo)
    }

    @Test
    fun ignoresRefreshResponseThatArrivesWhileMoving() = runTest {
        val fixture = refreshedFixture()
        val getTimeGate = CompletableDeferred<Unit>()
        fixture.demoClock.getTimeGate = getTimeGate
        fixture.demoClock.moveGate = CompletableDeferred()
        fixture.viewModel.refresh()
        runCurrent()
        fixture.viewModel.moveTo(DemoMoment.Locked)
        runCurrent()

        fixture.demoClock.serverTime = initialTime.plusSeconds(60)
        getTimeGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(DemoClockUiState.Visible(initialTime, isMoving = true), fixture.state)
    }
}
