package hr.foi.pitwall.core.domain

interface ReminderScheduler {
    fun reschedule()

    fun cancel()

    suspend fun reset()
}
