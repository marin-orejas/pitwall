package hr.foi.pitwall.core.data

import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import hr.foi.pitwall.core.domain.ReminderScheduler
import java.time.Duration
import javax.inject.Inject

class WorkManagerReminderScheduler @Inject constructor(
    private val workManager: WorkManager,
) : ReminderScheduler {
    override fun reschedule() = enqueue(Duration.ZERO, ExistingWorkPolicy.REPLACE)

    override fun cancel() {
        workManager.cancelUniqueWork(WORK_NAME)
    }

    // The running worker calls this, and REPLACE would cancel the worker itself.
    internal fun scheduleNext(delay: Duration) = enqueue(delay, ExistingWorkPolicy.APPEND_OR_REPLACE)

    private fun enqueue(delay: Duration, policy: ExistingWorkPolicy) {
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay)
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .build()
        workManager.enqueueUniqueWork(WORK_NAME, policy, request)
    }

    internal companion object {
        const val WORK_NAME = "prediction-reminder"
    }
}
