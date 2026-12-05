package hr.foi.pitwall.core.data

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class ReleaseBaseUrlTest {
    @Test
    fun releaseBuildCallsTheBackendOverHttps() {
        val retrofit = NetworkModule.provideRetrofit(OkHttpClient())

        assertEquals("https", retrofit.baseUrl().scheme)
    }
}
