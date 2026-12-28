package hr.foi.pitwall.core.domain

import java.time.Duration

data class ReminderSettings(
    val isEnabled: Boolean = false,
    val offset: ReminderOffset = ReminderOffset.ThreeHours,
)

enum class ReminderOffset(val duration: Duration) {
    OneHour(Duration.ofHours(1)),
    ThreeHours(Duration.ofHours(3)),
    OneDay(Duration.ofHours(24)),
}

interface ReminderSettingsRepository {
    suspend fun getSettings(): Result<ReminderSettings>

    suspend fun saveSettings(settings: ReminderSettings): Result<Unit>
}
