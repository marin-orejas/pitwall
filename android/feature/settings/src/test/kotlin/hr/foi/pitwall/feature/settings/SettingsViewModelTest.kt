package hr.foi.pitwall.feature.settings

import hr.foi.pitwall.core.domain.ReminderOffset
import hr.foi.pitwall.core.domain.ReminderScheduler
import hr.foi.pitwall.core.domain.ReminderSettings
import hr.foi.pitwall.core.domain.ReminderSettingsRepository
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private class FakeReminderSettingsRepository(
        var saved: ReminderSettings,
        private val gate: CompletableDeferred<Unit>? = null,
    ) : ReminderSettingsRepository {
        var failure: IOException? = null

        override suspend fun getSettings(): Result<ReminderSettings> {
            gate?.await()
            return failure?.let { Result.failure(it) } ?: Result.success(saved)
        }

        override suspend fun saveSettings(settings: ReminderSettings): Result<Unit> {
            yield()
            failure?.let { return Result.failure(it) }
            saved = settings
            return Result.success(Unit)
        }
    }

    private class FakeReminderScheduler(
        private val repository: FakeReminderSettingsRepository,
        var scheduledWith: ReminderSettings? = null,
    ) : ReminderScheduler {
        override fun reschedule() {
            scheduledWith = repository.saved
        }

        override fun cancel() {
            scheduledWith = null
        }

        override suspend fun reset() = cancel()
    }

    private val disabled = ReminderSettings(isEnabled = false, offset = ReminderOffset.OneDay)
    private val enabled = ReminderSettings(isEnabled = true, offset = ReminderOffset.OneDay)

    @Test
    fun showsLoadingUntilSavedSettingsArrive() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeReminderSettingsRepository(enabled, gate)

        val viewModel = SettingsViewModel(repository, FakeReminderScheduler(repository))
        runCurrent()

        assertEquals(SettingsUiState.Loading, viewModel.uiState.value)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(SettingsUiState.Success(enabled), viewModel.uiState.value)
    }

    @Test
    fun showsEarlierChoiceInNewViewModel() = runTest {
        val repository = FakeReminderSettingsRepository(disabled)
        val scheduler = FakeReminderScheduler(repository)
        val viewModel = SettingsViewModel(repository, scheduler)
        advanceUntilIdle()
        viewModel.enableReminders(isPermissionGranted = true)
        advanceUntilIdle()
        viewModel.selectOffset(ReminderOffset.OneHour)
        advanceUntilIdle()

        val newViewModel = SettingsViewModel(repository, scheduler)
        advanceUntilIdle()

        assertEquals(
            SettingsUiState.Success(ReminderSettings(isEnabled = true, offset = ReminderOffset.OneHour)),
            newViewModel.uiState.value,
        )
    }

    @Test
    fun enablesRemindersWithSameOffsetWhenPermissionIsGranted() = runTest {
        val repository = FakeReminderSettingsRepository(disabled)
        val viewModel = SettingsViewModel(repository, FakeReminderScheduler(repository))
        advanceUntilIdle()

        viewModel.enableReminders(isPermissionGranted = true)
        advanceUntilIdle()

        assertEquals(SettingsUiState.Success(enabled), viewModel.uiState.value)
        assertEquals(enabled, repository.saved)
    }

    @Test
    fun schedulesReminderWithSavedSettingsWhenEnabled() = runTest {
        val repository = FakeReminderSettingsRepository(disabled)
        val scheduler = FakeReminderScheduler(repository)
        val viewModel = SettingsViewModel(repository, scheduler)
        advanceUntilIdle()

        viewModel.enableReminders(isPermissionGranted = true)
        advanceUntilIdle()

        assertEquals(enabled, scheduler.scheduledWith)
    }

    @Test
    fun keepsRemindersDisabledWhenPermissionIsDenied() = runTest {
        val repository = FakeReminderSettingsRepository(disabled)
        val scheduler = FakeReminderScheduler(repository)
        val viewModel = SettingsViewModel(repository, scheduler)
        advanceUntilIdle()

        viewModel.enableReminders(isPermissionGranted = false)
        advanceUntilIdle()

        assertEquals(SettingsUiState.Success(disabled, isPermissionDenied = true), viewModel.uiState.value)
        assertEquals(disabled, repository.saved)
        assertNull(scheduler.scheduledWith)
    }

    @Test
    fun clearsPermissionDeniedWhenPermissionIsGrantedLater() = runTest {
        val repository = FakeReminderSettingsRepository(disabled)
        val viewModel = SettingsViewModel(repository, FakeReminderScheduler(repository))
        advanceUntilIdle()
        viewModel.enableReminders(isPermissionGranted = false)
        advanceUntilIdle()

        viewModel.enableReminders(isPermissionGranted = true)
        advanceUntilIdle()

        assertEquals(SettingsUiState.Success(enabled, isPermissionDenied = false), viewModel.uiState.value)
    }

    @Test
    fun keepsOffsetWhenRemindersAreDisabled() = runTest {
        val repository = FakeReminderSettingsRepository(enabled)
        val viewModel = SettingsViewModel(repository, FakeReminderScheduler(repository))
        advanceUntilIdle()

        viewModel.disableReminders()
        advanceUntilIdle()

        assertEquals(SettingsUiState.Success(disabled), viewModel.uiState.value)
        assertEquals(disabled, repository.saved)
    }

    @Test
    fun cancelsScheduledReminderWhenRemindersAreDisabled() = runTest {
        val repository = FakeReminderSettingsRepository(enabled)
        val scheduler = FakeReminderScheduler(repository, scheduledWith = enabled)
        val viewModel = SettingsViewModel(repository, scheduler)
        advanceUntilIdle()

        viewModel.disableReminders()
        advanceUntilIdle()

        assertNull(scheduler.scheduledWith)
    }

    @Test
    fun savesAndShowsEachSelectedOffset() = runTest {
        ReminderOffset.entries.forEach { offset ->
            val otherOffset = ReminderOffset.entries.first { it != offset }
            val repository = FakeReminderSettingsRepository(enabled.copy(offset = otherOffset))
            val viewModel = SettingsViewModel(repository, FakeReminderScheduler(repository))
            advanceUntilIdle()

            viewModel.selectOffset(offset)
            advanceUntilIdle()

            assertEquals(SettingsUiState.Success(enabled.copy(offset = offset)), viewModel.uiState.value)
            assertEquals(enabled.copy(offset = offset), repository.saved)
        }
    }

    @Test
    fun reschedulesReminderWithNewOffsetWhenRemindersAreEnabled() = runTest {
        val repository = FakeReminderSettingsRepository(enabled)
        val scheduler = FakeReminderScheduler(repository, scheduledWith = enabled)
        val viewModel = SettingsViewModel(repository, scheduler)
        advanceUntilIdle()

        viewModel.selectOffset(ReminderOffset.OneHour)
        advanceUntilIdle()

        assertEquals(enabled.copy(offset = ReminderOffset.OneHour), scheduler.scheduledWith)
    }

    @Test
    fun savesOffsetWithoutSchedulingWhenRemindersAreDisabled() = runTest {
        val repository = FakeReminderSettingsRepository(disabled)
        val scheduler = FakeReminderScheduler(repository)
        val viewModel = SettingsViewModel(repository, scheduler)
        advanceUntilIdle()

        viewModel.selectOffset(ReminderOffset.OneHour)
        advanceUntilIdle()

        assertEquals(disabled.copy(offset = ReminderOffset.OneHour), repository.saved)
        assertNull(scheduler.scheduledWith)
    }

    @Test
    fun showsErrorUntilTheSettingsCanBeLoaded() = runTest {
        val repository = FakeReminderSettingsRepository(enabled)
        repository.failure = IOException()
        val viewModel = SettingsViewModel(repository, FakeReminderScheduler(repository))
        advanceUntilIdle()
        assertEquals(SettingsUiState.Error, viewModel.uiState.value)
        repository.failure = null

        viewModel.retry()
        advanceUntilIdle()

        assertEquals(SettingsUiState.Success(enabled), viewModel.uiState.value)
    }

    @Test
    fun showsErrorAndSchedulesNothingWhenSavingFails() = runTest {
        val repository = FakeReminderSettingsRepository(disabled)
        val scheduler = FakeReminderScheduler(repository)
        val viewModel = SettingsViewModel(repository, scheduler)
        advanceUntilIdle()
        repository.failure = IOException()

        viewModel.enableReminders(isPermissionGranted = true)
        advanceUntilIdle()

        assertEquals(SettingsUiState.Error, viewModel.uiState.value)
        assertNull(scheduler.scheduledWith)
    }

    @Test
    fun showsRemindersAsDisabledWhenThePermissionIsTakenAway() {
        assertEquals(
            SettingsUiState.Success(disabled, isPermissionDenied = true),
            SettingsUiState.Success(enabled).withoutPermission(),
        )
    }

    @Test
    fun showsNoPermissionWarningWhileRemindersAreDisabled() {
        assertEquals(SettingsUiState.Success(disabled), SettingsUiState.Success(disabled).withoutPermission())
    }

    @Test
    fun ignoresEnablingWhileLoading() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeReminderSettingsRepository(disabled, gate)
        val scheduler = FakeReminderScheduler(repository)
        val viewModel = SettingsViewModel(repository, scheduler)
        runCurrent()

        viewModel.enableReminders(isPermissionGranted = true)
        runCurrent()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(SettingsUiState.Success(disabled), viewModel.uiState.value)
        assertEquals(disabled, repository.saved)
        assertNull(scheduler.scheduledWith)
    }

    @Test
    fun ignoresDisablingWhileLoading() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeReminderSettingsRepository(enabled, gate)
        val scheduler = FakeReminderScheduler(repository, scheduledWith = enabled)
        val viewModel = SettingsViewModel(repository, scheduler)
        runCurrent()

        viewModel.disableReminders()
        runCurrent()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(SettingsUiState.Success(enabled), viewModel.uiState.value)
        assertEquals(enabled, repository.saved)
        assertEquals(enabled, scheduler.scheduledWith)
    }

    @Test
    fun ignoresOffsetSelectionWhileLoading() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository = FakeReminderSettingsRepository(enabled, gate)
        val scheduler = FakeReminderScheduler(repository, scheduledWith = enabled)
        val viewModel = SettingsViewModel(repository, scheduler)
        runCurrent()

        viewModel.selectOffset(ReminderOffset.OneHour)
        runCurrent()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(SettingsUiState.Success(enabled), viewModel.uiState.value)
        assertEquals(enabled, repository.saved)
        assertEquals(enabled, scheduler.scheduledWith)
    }
}
