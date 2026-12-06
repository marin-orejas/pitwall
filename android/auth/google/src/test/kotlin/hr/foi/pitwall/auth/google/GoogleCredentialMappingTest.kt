package hr.foi.pitwall.auth.google

import android.os.Bundle
import androidx.credentials.CustomCredential
import androidx.credentials.PasswordCredential
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
class GoogleCredentialMappingTest {
    @Test
    fun readsTheIdTokenFromAGoogleCredential() {
        val idToken = unsignedJwt("""{"alg":"none"}""", """{"sub":"1","email":"ana@example.com"}""")
        val credential = GoogleIdTokenCredential.Builder()
            .setId("ana@example.com")
            .setIdToken(idToken)
            .build()

        assertEquals(GoogleCredentialResult.Token(idToken), credential.toGoogleCredentialResult())
    }

    @Test
    fun hidesTheIdTokenInToString() {
        val text = GoogleCredentialResult.Token("google-id-token").toString()

        assertFalse(text.contains("google-id-token"))
    }

    @Test
    fun rejectsOtherCredentialTypes() {
        val credential = PasswordCredential("ana@example.com", "password1")

        assertEquals(GoogleCredentialResult.Failed, credential.toGoogleCredentialResult())
    }

    @Test
    fun rejectsAMalformedGoogleCredential() {
        val credential = CustomCredential(GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, Bundle())

        assertEquals(GoogleCredentialResult.Failed, credential.toGoogleCredentialResult())
    }

    @Test
    fun mapsCancellationToCancelled() {
        val result = GetCredentialCancellationException("closed").toGoogleCredentialResult()

        assertEquals(GoogleCredentialResult.Cancelled, result)
    }

    @Test
    fun mapsNoCredentialToFailed() {
        val result = NoCredentialException("no account").toGoogleCredentialResult()

        assertEquals(GoogleCredentialResult.Failed, result)
    }

    @Test
    fun mapsOtherErrorsToFailed() {
        val result = GetCredentialUnknownException("unknown").toGoogleCredentialResult()

        assertEquals(GoogleCredentialResult.Failed, result)
    }

    @Test
    fun failsWithoutTheWebClientId() = runTest {
        val result = CredentialManagerGoogleCredentialSource().getIdToken(RuntimeEnvironment.getApplication())

        assertEquals(GoogleCredentialResult.Failed, result)
    }

    private fun unsignedJwt(header: String, payload: String): String {
        val encoder = Base64.getUrlEncoder().withoutPadding()
        return listOf(header, payload, "signature").joinToString(".") { encoder.encodeToString(it.toByteArray()) }
    }
}
