package hr.foi.pitwall.core.domain

import java.time.Instant

interface DemoClock {
    suspend fun getTime(): Result<Instant?>

    suspend fun moveTo(time: Instant): Result<Instant>
}
