package hr.foi.pitwall.core.domain

import java.time.Instant

interface ServerClock {
    suspend fun sync(): Result<Unit>

    fun now(): Instant
}
