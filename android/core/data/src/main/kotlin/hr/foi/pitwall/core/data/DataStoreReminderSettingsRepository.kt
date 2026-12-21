package hr.foi.pitwall.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import hr.foi.pitwall.core.domain.ReminderOffset
import hr.foi.pitwall.core.domain.ReminderSettings
import hr.foi.pitwall.core.domain.ReminderSettingsRepository
import kotlinx.coroutines.flow.first
import java.time.Instant
import javax.inject.Inject

class DataStoreReminderSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : ReminderSettingsRepository {
    override suspend fun getSettings(): ReminderSettings {
        val preferences = dataStore.data.first()
        val defaults = ReminderSettings()
        return ReminderSettings(
            isEnabled = preferences[IS_ENABLED] ?: defaults.isEnabled,
            offset = preferences[OFFSET]?.let(ReminderOffset::valueOf) ?: defaults.offset,
        )
    }

    override suspend fun saveSettings(settings: ReminderSettings) {
        dataStore.edit {
            it[IS_ENABLED] = settings.isEnabled
            it[OFFSET] = settings.offset.name
        }
    }

    internal suspend fun getLastRemindedLock(): Instant? =
        dataStore.data.first()[LAST_REMINDED_LOCK]?.let(Instant::ofEpochMilli)

    internal suspend fun saveLastRemindedLock(locksAt: Instant) {
        dataStore.edit { it[LAST_REMINDED_LOCK] = locksAt.toEpochMilli() }
    }

    private companion object {
        val IS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val OFFSET = stringPreferencesKey("reminder_offset")
        val LAST_REMINDED_LOCK = longPreferencesKey("last_reminded_lock")
    }
}
