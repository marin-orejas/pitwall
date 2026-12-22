package hr.foi.pitwall.core.domain

interface LeagueRepository {
    suspend fun getLeagues(): Result<List<League>>

    suspend fun createLeague(name: String): Result<League>

    suspend fun joinLeague(inviteCode: String): Result<League>

    suspend fun getStandings(leagueId: Int): Result<LeagueStandings>
}

class LeagueNotFoundException : Exception()

class AlreadyMemberException : Exception()
