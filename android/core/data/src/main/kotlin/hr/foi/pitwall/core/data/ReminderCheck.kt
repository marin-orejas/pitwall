package hr.foi.pitwall.core.data

import hr.foi.pitwall.core.domain.AuthSession
import hr.foi.pitwall.core.domain.PredictionRepository
import hr.foi.pitwall.core.domain.RaceRepository
import hr.foi.pitwall.core.domain.RaceStatus
import hr.foi.pitwall.core.domain.ReminderNotifier
import hr.foi.pitwall.core.domain.ServerClock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

class ReminderCheck @Inject constructor(
    private val settingsRepository: DataStoreReminderSettingsRepository,
    private val authSession: AuthSession,
    private val raceRepository: RaceRepository,
    private val predictionRepository: PredictionRepository,
    private val serverClock: ServerClock,
    private val notifier: ReminderNotifier,
) {
    suspend fun run(): Result<Duration?> {
        val settings = settingsRepository.getSettings().getOrElse { return Result.failure(it) }
        if (!settings.isEnabled || !authSession.isSignedIn()) {
            return Result.success(null)
        }
        serverClock.sync().onFailure { return Result.failure(it) }
        val races = raceRepository.getRaces().getOrElse { return Result.failure(it) }
        races.filter { it.status == RaceStatus.Upcoming }.forEach { summary ->
            val race = raceRepository.getRace(summary.id).getOrElse { return Result.failure(it) }
            val locksAt = race.predictionLocksAt ?: return@forEach
            if (locksAt <= serverClock.now()) {
                return@forEach
            }
            val prediction = predictionRepository.getPrediction(race.id).getOrElse { return Result.failure(it) }
            if (prediction != null) {
                return@forEach
            }
            val remindAt = locksAt.minus(settings.offset.duration)
            val delay = Duration.between(serverClock.now(), remindAt)
            if (delay > Duration.ZERO) {
                return Result.success(delay)
            }
            val lastReminder = settingsRepository.getLastReminder().getOrElse { return Result.failure(it) }
            if (remindAt > (lastReminder ?: Instant.MIN) && notifier.notify(race.id, race.name, locksAt)) {
                settingsRepository.saveLastReminder(remindAt).onFailure { return Result.failure(it) }
            }
        }
        return Result.success(null)
    }
}
