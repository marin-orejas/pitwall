package hr.foi.pitwall.auth.google

import android.annotation.SuppressLint
import android.content.Context
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import javax.inject.Inject

internal class CredentialManagerGoogleCredentialSource @Inject constructor() : GoogleCredentialSource {
    override suspend fun getIdToken(activityContext: Context): GoogleCredentialResult {
        val serverClientId = activityContext.webClientId() ?: return GoogleCredentialResult.Failed
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(serverClientId).build())
            .build()
        return try {
            CredentialManager.create(activityContext)
                .getCredential(activityContext, request)
                .credential
                .toGoogleCredentialResult()
        } catch (e: GetCredentialException) {
            e.toGoogleCredentialResult()
        }
    }
}

@SuppressLint("DiscouragedApi")
private fun Context.webClientId(): String? {
    val id = resources.getIdentifier("default_web_client_id", "string", packageName)
    return if (id == 0) null else getString(id)
}

internal fun Credential.toGoogleCredentialResult(): GoogleCredentialResult {
    if (this !is CustomCredential || type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        return GoogleCredentialResult.Failed
    }
    return try {
        GoogleCredentialResult.Token(GoogleIdTokenCredential.createFrom(data).idToken)
    } catch (e: GoogleIdTokenParsingException) {
        GoogleCredentialResult.Failed
    }
}

internal fun GetCredentialException.toGoogleCredentialResult(): GoogleCredentialResult =
    if (this is GetCredentialCancellationException) GoogleCredentialResult.Cancelled else GoogleCredentialResult.Failed
