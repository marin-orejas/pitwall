package hr.foi.pitwall.core.data

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val reminderCheck: ReminderCheck,
    private val scheduler: WorkManagerReminderScheduler,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result =
        reminderCheck.run().fold(
            onSuccess = { delay ->
                delay?.let(scheduler::scheduleNext)
                Result.success()
            },
            onFailure = { Result.retry() },
        )
}
