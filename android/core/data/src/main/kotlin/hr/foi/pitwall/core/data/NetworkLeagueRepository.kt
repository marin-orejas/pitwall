package hr.foi.pitwall.core.data

import hr.foi.pitwall.core.domain.AlreadyMemberException
import hr.foi.pitwall.core.domain.League
import hr.foi.pitwall.core.domain.LeagueNotFoundException
import hr.foi.pitwall.core.domain.LeagueRace
import hr.foi.pitwall.core.domain.LeagueRepository
import hr.foi.pitwall.core.domain.LeagueStandings
import hr.foi.pitwall.core.domain.MemberPicks
import hr.foi.pitwall.core.domain.MemberRace
import hr.foi.pitwall.core.domain.Standing
import retrofit2.HttpException
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_NOT_FOUND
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

    override suspend fun joinLeague(inviteCode: String): Result<League> {
        val result = apiResult { api.joinLeague(JoinLeagueRequest(inviteCode)).toLeague() }
        val error = result.exceptionOrNull()
        return when ((error as? HttpException)?.code()) {
            HTTP_NOT_FOUND -> Result.failure(LeagueNotFoundException())
            HTTP_CONFLICT -> Result.failure(AlreadyMemberException())
            else -> result
        }
    }

    override suspend fun getStandings(leagueId: Int): Result<LeagueStandings> = apiResult {
        val response = api.getStandings(leagueId)
        LeagueStandings(
            leagueName = response.leagueName,
            hasScores = response.hasScores,
            standings = response.standings.map { it.toStanding() },
        )
    }

    override suspend fun getRace(leagueId: Int, raceId: Int): Result<LeagueRace> = apiResult {
        val response = api.getRace(leagueId, raceId)
        LeagueRace(
            raceName = response.raceName,
            status = response.status,
            members = response.members.map { it.toMemberRace() },
        )
    }

    private fun LeagueResponse.toLeague() = League(id = id, name = name, inviteCode = inviteCode)

    private fun StandingResponse.toStanding() = Standing(
        userId = userId,
        displayName = displayName,
        position = position,
        points = points,
        isCurrentUser = isCurrentUser,
    )

    private fun MemberRaceResponse.toMemberRace() = MemberRace(
        userId = userId,
        displayName = displayName,
        isCurrentUser = isCurrentUser,
        hasPrediction = hasPrediction,
        picks = picks?.let {
            MemberPicks(
                pole = it.pole.toDriver(),
                first = it.first.toDriver(),
                second = it.second.toDriver(),
                third = it.third.toDriver(),
                fastestLap = it.fastestLap.toDriver(),
            )
        },
        points = points,
    )
}
