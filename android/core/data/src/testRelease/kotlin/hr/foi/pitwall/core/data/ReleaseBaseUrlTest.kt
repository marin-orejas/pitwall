package hr.foi.pitwall.core.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ReleaseBaseUrlTest {
    @Test
    fun releaseBuildCallsTheBackendOverHttps() {
        val retrofit = NetworkModule.provideRetrofit()

        assertEquals("https", retrofit.baseUrl().scheme)
    }
}
