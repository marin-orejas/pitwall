package hr.foi.pitwall.core.domain

interface RaceRepository {
    suspend fun getRaces(): Result<List<RaceSummary>>

    suspend fun getRace(id: Int): Result<RaceWeekend>
}
