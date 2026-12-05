package hr.foi.pitwall.core.data

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class DebugBaseUrlTest {
    @Test
    fun debugBuildCallsTheLocalBackend() {
        val retrofit = NetworkModule.provideRetrofit(OkHttpClient())

        assertEquals("http://localhost:5000/", retrofit.baseUrl().toString())
    }
}
