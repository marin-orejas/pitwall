package hr.foi.pitwall.core.data

import android.os.SystemClock
import hr.foi.pitwall.core.domain.ServerClock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NetworkServerClock internal constructor(
    private val api: TimeApi,
    private val elapsedMillis: () -> Long,
) : ServerClock {
    private var serverTimeAtBoot: Instant? = null

    @Inject
    constructor(api: TimeApi) : this(api, SystemClock::elapsedRealtime)

    override suspend fun sync(): Result<Unit> = apiResult {
        val sentAt = elapsedMillis()
        val serverTime = parseInstant(api.getTime().utcNow)
        val receivedAt = elapsedMillis()
        serverTimeAtBoot = serverTime.minusMillis((sentAt + receivedAt) / 2)
    }

    override fun now(): Instant =
        checkNotNull(serverTimeAtBoot) { "The server clock is not synced" }.plusMillis(elapsedMillis())
}
