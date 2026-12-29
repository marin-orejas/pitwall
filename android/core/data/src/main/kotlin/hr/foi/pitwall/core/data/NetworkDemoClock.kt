package hr.foi.pitwall.core.data

import hr.foi.pitwall.core.domain.DemoClock
import retrofit2.HttpException
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.time.Instant
import javax.inject.Inject

class NetworkDemoClock @Inject constructor(
    private val api: DevClockApi,
) : DemoClock {
    override suspend fun getTime(): Result<Instant?> {
        val result = apiResult { parseInstant(api.getClock().utcNow) }
        val error = result.exceptionOrNull()
        return if (error is HttpException && error.code() == HTTP_NOT_FOUND) Result.success(null) else result
    }

    override suspend fun moveTo(time: Instant): Result<Instant> = apiResult {
        parseInstant(api.moveClock(ClockRequest(time.toString())).utcNow)
    }
}
