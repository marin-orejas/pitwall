package hr.foi.pitwall

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import java.time.Instant
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ReminderNotificationTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val notifications = shadowOf(application.getSystemService(NotificationManager::class.java))
    private val lasVegasLock = Instant.parse("2026-11-21T04:00:00Z")
    private val deviceZone = TimeZone.getDefault()

    @Before
    fun useZagrebTime() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Zagreb"))
    }

    @After
    fun restoreZone() {
        TimeZone.setDefault(deviceZone)
    }

    @Test
    fun showsTheRaceNameAndTheLocalLockTime() {
        shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        ReminderNotification(application).notify(42, "Las Vegas Grand Prix", lasVegasLock)

        val extras = notifications.getNotification(42).extras
        assertEquals("Las Vegas Grand Prix", extras.getString(Notification.EXTRA_TITLE))
        assertEquals(
            application.getString(R.string.reminder_text, "subota 21.11. 05:00"),
            extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
        )
    }

    @Test
    fun opensTheRaceOfTheTappedReminder() {
        shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        ReminderNotification(application).notify(42, "Las Vegas Grand Prix", lasVegasLock)

        val pendingIntent = shadowOf(notifications.getNotification(42).contentIntent)
        assertEquals(MainActivity::class.java.name, pendingIntent.savedIntent.component?.className)
        assertEquals(42, pendingIntent.savedIntent.extras?.reminderRaceId())
        assertTrue(pendingIntent.isImmutable)
    }

    @Test
    fun keepsRemindersOfTwoRacesApart() {
        shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notifier = ReminderNotification(application)

        notifier.notify(42, "Las Vegas Grand Prix", lasVegasLock)
        notifier.notify(43, "Qatar Grand Prix", lasVegasLock.plusSeconds(604_800))

        assertNotNull(notifications.getNotification(42))
        val qatar = shadowOf(notifications.getNotification(43).contentIntent)
        assertEquals(43, qatar.savedIntent.extras?.reminderRaceId())
    }

    @Test
    fun removesTheShownReminder() {
        shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val notifier = ReminderNotification(application)
        notifier.notify(42, "Las Vegas Grand Prix", lasVegasLock)

        notifier.clear()

        assertNull(notifications.getNotification(42))
    }

    @Test
    fun showsNothingWithoutThePermission() {
        shadowOf(application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        val isShown = ReminderNotification(application).notify(42, "Las Vegas Grand Prix", lasVegasLock)

        assertFalse(isShown)
        assertNull(notifications.getNotification(42))
    }
}
