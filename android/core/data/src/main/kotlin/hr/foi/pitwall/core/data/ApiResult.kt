package hr.foi.pitwall.core.data

import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.time.format.DateTimeParseException

internal suspend fun <T> apiResult(call: suspend () -> T): Result<T> =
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
