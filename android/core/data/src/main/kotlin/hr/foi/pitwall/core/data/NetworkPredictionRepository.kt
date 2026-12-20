package hr.foi.pitwall.core.data

import hr.foi.pitwall.core.domain.Driver
import hr.foi.pitwall.core.domain.Prediction
import hr.foi.pitwall.core.domain.PredictionLockedException
import hr.foi.pitwall.core.domain.PredictionRepository
import retrofit2.HttpException
import java.net.HttpURLConnection.HTTP_CONFLICT
import javax.inject.Inject

class NetworkPredictionRepository @Inject constructor(
    private val api: PredictionApi,
) : PredictionRepository {
    override suspend fun getDrivers(): Result<List<Driver>> = apiResult {
        api.getDrivers().map { Driver(id = it.id, givenName = it.givenName, familyName = it.familyName) }
    }

    override suspend fun getPrediction(raceId: Int): Result<Prediction?> = apiResult {
        val response = api.getPrediction(raceId)
        if (!response.isSuccessful) {
            throw HttpException(response)
        }
        response.body()?.let {
            Prediction(
                poleDriverId = it.poleDriverId,
                firstDriverId = it.firstDriverId,
                secondDriverId = it.secondDriverId,
                thirdDriverId = it.thirdDriverId,
                fastestLapDriverId = it.fastestLapDriverId,
            )
        }
    }

    override suspend fun savePrediction(raceId: Int, prediction: Prediction): Result<Unit> {
        val result = apiResult {
            api.savePrediction(
                raceId,
                PredictionDto(
                    poleDriverId = prediction.poleDriverId,
                    firstDriverId = prediction.firstDriverId,
                    secondDriverId = prediction.secondDriverId,
                    thirdDriverId = prediction.thirdDriverId,
                    fastestLapDriverId = prediction.fastestLapDriverId,
                ),
            )
        }
        val error = result.exceptionOrNull()
        return if (error is HttpException && error.code() == HTTP_CONFLICT) {
            Result.failure(PredictionLockedException())
        } else {
            result
        }
    }
}
