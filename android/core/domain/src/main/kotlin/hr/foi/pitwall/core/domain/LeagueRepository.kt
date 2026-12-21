package hr.foi.pitwall.core.domain

interface LeagueRepository {
    suspend fun getLeagues(): Result<List<League>>

    suspend fun createLeague(name: String): Result<League>
}
