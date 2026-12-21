package hr.foi.pitwall.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import hr.foi.pitwall.core.domain.ReminderOffset
import hr.foi.pitwall.core.domain.ReminderSettings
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
import java.time.Instant

class DataStoreReminderSettingsRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var scope = CoroutineScope(Dispatchers.IO)
    private var repository = openRepository()

    private val remindedAt = Instant.parse("2026-11-21T01:00:00Z")

    @After
    fun closeDataStore() = runBlocking {
        scope.coroutineContext.job.cancelAndJoin()
    }

    private fun openRepository() = DataStoreReminderSettingsRepository(
        PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(folder.root, "settings.preferences_pb") },
        ),
    )

    private suspend fun restartApp() {
        scope.coroutineContext.job.cancelAndJoin()
        scope = CoroutineScope(Dispatchers.IO)
        repository = openRepository()
    }

    @Test
    fun isDisabledWithThreeHoursByDefault() = runTest {
        val settings = repository.getSettings().getOrThrow()

        assertEquals(ReminderSettings(isEnabled = false, offset = ReminderOffset.ThreeHours), settings)
    }

    @Test
    fun returnsTheSavedSettingsForEachOffset() = runTest {
        ReminderOffset.entries.forEach { offset ->
            val saved = ReminderSettings(isEnabled = true, offset = offset)

            repository.saveSettings(saved)

            assertEquals(saved, repository.getSettings().getOrThrow())
        }
    }

    @Test
    fun keepsTheSettingsForEachOffsetAfterAnAppRestart() = runTest {
        ReminderOffset.entries.forEach { offset ->
            val saved = ReminderSettings(isEnabled = true, offset = offset)
            repository.saveSettings(saved)

            restartApp()

            assertEquals(saved, repository.getSettings().getOrThrow())
        }
    }

    @Test
    fun keepsTheOffsetWhenRemindersAreDisabled() = runTest {
        repository.saveSettings(ReminderSettings(isEnabled = true, offset = ReminderOffset.OneDay))
        val disabled = ReminderSettings(isEnabled = false, offset = ReminderOffset.OneDay)

        repository.saveSettings(disabled)

        assertEquals(disabled, repository.getSettings().getOrThrow())
    }

    @Test
    fun hasNoLastReminderAtFirst() = runTest {
        assertNull(repository.getLastReminder().getOrThrow())
    }

    @Test
    fun returnsTheLatestSavedReminder() = runTest {
        repository.saveLastReminder(remindedAt)
        assertEquals(remindedAt, repository.getLastReminder().getOrThrow())
        val nextReminder = Instant.parse("2026-11-28T15:00:00Z")

        repository.saveLastReminder(nextReminder)

        assertEquals(nextReminder, repository.getLastReminder().getOrThrow())
    }

    @Test
    fun keepsTheLastReminderAfterAnAppRestart() = runTest {
        repository.saveLastReminder(remindedAt)

        restartApp()

        assertEquals(remindedAt, repository.getLastReminder().getOrThrow())
    }

    @Test
    fun savingTheSettingsKeepsTheLastReminder() = runTest {
        repository.saveLastReminder(remindedAt)

        repository.saveSettings(ReminderSettings(isEnabled = true, offset = ReminderOffset.OneHour))

        assertEquals(remindedAt, repository.getLastReminder().getOrThrow())
    }

    @Test
    fun clearingTheLastReminderKeepsTheSettings() = runTest {
        val saved = ReminderSettings(isEnabled = true, offset = ReminderOffset.OneHour)
        repository.saveSettings(saved)
        repository.saveLastReminder(remindedAt)

        repository.clearLastReminder()

        assertNull(repository.getLastReminder().getOrThrow())
        assertEquals(saved, repository.getSettings().getOrThrow())
    }

    @Test
    fun failsWhenTheFileCannotBeRead() = runTest {
        File(folder.root, "settings.preferences_pb").writeText("not preferences")

        assertTrue(repository.getSettings().isFailure)
        assertTrue(repository.saveSettings(ReminderSettings()).isFailure)
    }

    @Test
    fun savingTheLastReminderKeepsTheSettings() = runTest {
        val saved = ReminderSettings(isEnabled = true, offset = ReminderOffset.OneHour)
        repository.saveSettings(saved)

        repository.saveLastReminder(remindedAt)

        assertEquals(saved, repository.getSettings().getOrThrow())
    }
}
