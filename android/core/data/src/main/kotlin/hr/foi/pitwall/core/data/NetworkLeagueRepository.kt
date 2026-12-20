package hr.foi.pitwall.core.data

import hr.foi.pitwall.core.domain.League
import hr.foi.pitwall.core.domain.LeagueRepository
import javax.inject.Inject

class NetworkLeagueRepository @Inject constructor(
    private val api: LeagueApi,
) : LeagueRepository {
    override suspend fun getLeagues(): Result<List<League>> = apiResult {
        api.getLeagues().map { it.toLeague() }
    }

    override suspend fun createLeague(name: String): Result<League> = apiResult {
        api.createLeague(CreateLeagueRequest(name)).toLeague()
    }

    private fun LeagueResponse.toLeague() = League(id = id, name = name, inviteCode = inviteCode)
}
