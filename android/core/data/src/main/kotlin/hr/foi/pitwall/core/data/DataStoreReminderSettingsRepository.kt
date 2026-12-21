package hr.foi.pitwall.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import hr.foi.pitwall.core.domain.ReminderOffset
import hr.foi.pitwall.core.domain.ReminderSettings
import hr.foi.pitwall.core.domain.ReminderSettingsRepository
import kotlinx.coroutines.flow.first
import java.io.IOException
import java.time.Instant
import javax.inject.Inject

class DataStoreReminderSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : ReminderSettingsRepository {
    override suspend fun getSettings(): Result<ReminderSettings> = read { preferences ->
        val defaults = ReminderSettings()
        ReminderSettings(
            isEnabled = preferences[IS_ENABLED] ?: defaults.isEnabled,
            offset = preferences[OFFSET]?.let(ReminderOffset::valueOf) ?: defaults.offset,
        )
    }

    override suspend fun saveSettings(settings: ReminderSettings): Result<Unit> = write {
        it[IS_ENABLED] = settings.isEnabled
        it[OFFSET] = settings.offset.name
    }

    internal suspend fun getLastReminder(): Result<Instant?> = read { preferences ->
        preferences[LAST_REMINDER]?.let(Instant::ofEpochMilli)
    }

    internal suspend fun saveLastReminder(remindedAt: Instant): Result<Unit> = write {
        it[LAST_REMINDER] = remindedAt.toEpochMilli()
    }

    internal suspend fun clearLastReminder(): Result<Unit> = write { it.remove(LAST_REMINDER) }

    private suspend fun <T> read(value: (Preferences) -> T): Result<T> =
        try {
            Result.success(value(dataStore.data.first()))
        } catch (e: IOException) {
            Result.failure(e)
        }

    private suspend fun write(change: (MutablePreferences) -> Unit): Result<Unit> =
        try {
            dataStore.edit { change(it) }
            Result.success(Unit)
        } catch (e: IOException) {
            Result.failure(e)
        }

    private companion object {
        val IS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val OFFSET = stringPreferencesKey("reminder_offset")
        val LAST_REMINDER = longPreferencesKey("last_reminder")
    }
}
