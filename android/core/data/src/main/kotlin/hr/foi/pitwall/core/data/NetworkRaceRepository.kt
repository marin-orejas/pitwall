package hr.foi.pitwall.core.data

import hr.foi.pitwall.core.domain.RaceRepository
import hr.foi.pitwall.core.domain.RaceSession
import hr.foi.pitwall.core.domain.RaceSummary
import hr.foi.pitwall.core.domain.RaceWeekend
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import javax.inject.Inject

class NetworkRaceRepository @Inject constructor(
    private val api: RaceApi,
) : RaceRepository {
    override suspend fun getRaces(): Result<List<RaceSummary>> = apiResult {
        api.getRaces().map { race ->
            RaceSummary(
                id = race.id,
                round = race.round,
                name = race.name,
                locality = race.locality,
                country = race.country,
                raceStartsAt = race.raceStartsAt?.let(::parseInstant),
                status = race.status,
            )
        }
    }

    override suspend fun getRace(id: Int): Result<RaceWeekend> = apiResult {
        val race = api.getRace(id)
        RaceWeekend(
            id = race.id,
            round = race.round,
            name = race.name,
            circuitName = race.circuitName,
            locality = race.locality,
            country = race.country,
            status = race.status,
            sessions = race.sessions.map { RaceSession(it.type, parseInstant(it.startsAt)) },
        )
    }

    private fun parseInstant(value: String): Instant = OffsetDateTime.parse(value).toInstant()

    private suspend fun <T> apiResult(call: suspend () -> T): Result<T> =
        try {
            Result.success(call())
        } catch (e: IOException) {
            Result.failure(e)
        } catch (e: HttpException) {
            Result.failure(e)
        } catch (e: SerializationException) {
            Result.failure(e)
        } catch (e: DateTimeParseException) {
            Result.failure(e)
        }
}
