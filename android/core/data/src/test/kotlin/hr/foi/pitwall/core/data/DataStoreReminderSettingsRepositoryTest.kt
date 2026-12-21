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

    private val lock = Instant.parse("2026-11-21T04:00:00Z")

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
        val settings = repository.getSettings()

        assertEquals(ReminderSettings(isEnabled = false, offset = ReminderOffset.ThreeHours), settings)
    }

    @Test
    fun returnsTheSavedSettingsForEachOffset() = runTest {
        ReminderOffset.entries.forEach { offset ->
            val saved = ReminderSettings(isEnabled = true, offset = offset)

            repository.saveSettings(saved)

            assertEquals(saved, repository.getSettings())
        }
    }

    @Test
    fun keepsTheSettingsForEachOffsetAfterAnAppRestart() = runTest {
        ReminderOffset.entries.forEach { offset ->
            val saved = ReminderSettings(isEnabled = true, offset = offset)
            repository.saveSettings(saved)

            restartApp()

            assertEquals(saved, repository.getSettings())
        }
    }

    @Test
    fun keepsTheOffsetWhenRemindersAreDisabled() = runTest {
        repository.saveSettings(ReminderSettings(isEnabled = true, offset = ReminderOffset.OneDay))
        val disabled = ReminderSettings(isEnabled = false, offset = ReminderOffset.OneDay)

        repository.saveSettings(disabled)

        assertEquals(disabled, repository.getSettings())
    }

    @Test
    fun hasNoLastRemindedLockAtFirst() = runTest {
        assertNull(repository.getLastRemindedLock())
    }

    @Test
    fun returnsTheLatestSavedRemindedLock() = runTest {
        repository.saveLastRemindedLock(lock)
        assertEquals(lock, repository.getLastRemindedLock())
        val nextLock = Instant.parse("2026-11-28T18:00:00Z")

        repository.saveLastRemindedLock(nextLock)

        assertEquals(nextLock, repository.getLastRemindedLock())
    }

    @Test
    fun keepsTheLastRemindedLockAfterAnAppRestart() = runTest {
        repository.saveLastRemindedLock(lock)

        restartApp()

        assertEquals(lock, repository.getLastRemindedLock())
    }

    @Test
    fun savingTheSettingsKeepsTheLastRemindedLock() = runTest {
        repository.saveLastRemindedLock(lock)

        repository.saveSettings(ReminderSettings(isEnabled = true, offset = ReminderOffset.OneHour))

        assertEquals(lock, repository.getLastRemindedLock())
    }

    @Test
    fun savingTheLastRemindedLockKeepsTheSettings() = runTest {
        val saved = ReminderSettings(isEnabled = true, offset = ReminderOffset.OneHour)
        repository.saveSettings(saved)

        repository.saveLastRemindedLock(lock)

        assertEquals(saved, repository.getSettings())
    }
}
