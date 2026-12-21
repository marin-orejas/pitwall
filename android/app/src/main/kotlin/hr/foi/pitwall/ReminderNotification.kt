package hr.foi.pitwall

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import hr.foi.pitwall.core.domain.ReminderNotifier
import hr.foi.pitwall.core.ui.formatLocalTime
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

private const val REMINDER_RACE_ID = "hr.foi.pitwall.REMINDER_RACE_ID"
private const val CHANNEL_ID = "reminders"

internal fun Bundle.putReminderRaceId(raceId: Int) = putInt(REMINDER_RACE_ID, raceId)

internal fun Bundle.reminderRaceId(): Int? =
    if (containsKey(REMINDER_RACE_ID)) getInt(REMINDER_RACE_ID) else null

internal class ReminderNotification @Inject constructor(
    @ApplicationContext private val context: Context,
) : ReminderNotifier {
    private val manager = NotificationManagerCompat.from(context)

    override fun notify(raceId: Int, raceName: String, locksAt: Instant): Boolean {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName(context.getString(R.string.reminder_channel))
                .build(),
        )
        manager.notify(
            raceId,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_calendar)
                .setContentTitle(raceName)
                .setContentText(
                    context.getString(R.string.reminder_text, formatLocalTime(locksAt, ZoneId.systemDefault())),
                )
                .setContentIntent(openPredictionIntent(raceId))
                .setAutoCancel(true)
                .build(),
        )
        return true
    }

    override fun clear() = manager.cancelAll()

    private fun openPredictionIntent(raceId: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtras(Bundle().apply { putReminderRaceId(raceId) })
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context,
            raceId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface ReminderNotificationModule {
    @Binds
    fun bindReminderNotifier(notification: ReminderNotification): ReminderNotifier
}
