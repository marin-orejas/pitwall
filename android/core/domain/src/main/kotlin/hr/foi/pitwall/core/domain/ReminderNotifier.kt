package hr.foi.pitwall.core.domain

import java.time.Instant

interface ReminderNotifier {
    fun notify(raceId: Int, raceName: String, locksAt: Instant): Boolean

    fun clear()
}
