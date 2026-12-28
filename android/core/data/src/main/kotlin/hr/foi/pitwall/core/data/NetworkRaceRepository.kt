package hr.foi.pitwall.core.data

import hr.foi.pitwall.core.domain.RaceRepository
import hr.foi.pitwall.core.domain.RaceSession
import hr.foi.pitwall.core.domain.RaceSummary
import hr.foi.pitwall.core.domain.RaceWeekend
import java.time.Instant
import java.time.OffsetDateTime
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
            predictionLocksAt = race.predictionLocksAt?.let(::parseInstant),
            sessions = race.sessions.map { RaceSession(it.type, parseInstant(it.startsAt)) },
            hasResults = race.hasResults,
        )
    }
}

internal fun parseInstant(value: String): Instant = OffsetDateTime.parse(value).toInstant()
