package hr.foi.pitwall.auth.google

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GoogleSignInViewModelTest {
    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private class FakeGoogleAuthClient(
        private val succeeds: Boolean,
        private val gate: CompletableDeferred<Unit>? = null,
    ) : GoogleAuthClient {
        val idTokens = mutableListOf<String>()

        override suspend fun signIn(idToken: String): Boolean {
            idTokens += idToken
            gate?.await()
            return succeeds
        }
    }

    @Test
    fun signsInWithTheIdToken() = runTest {
        val client = FakeGoogleAuthClient(succeeds = true)
        val viewModel = GoogleSignInViewModel(client)

        viewModel.onCredentialResult(GoogleCredentialResult.Token("id-token-ana"))
        advanceUntilIdle()

        assertEquals(listOf("id-token-ana"), client.idTokens)
        val state = viewModel.uiState.value
        assertTrue(state.signedIn)
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
    }

    @Test
    fun showsLoadingWhileSignInRuns() = runTest {
        val gate = CompletableDeferred<Unit>()
        val client = FakeGoogleAuthClient(succeeds = true, gate = gate)
        val viewModel = GoogleSignInViewModel(client)

        viewModel.onCredentialResult(GoogleCredentialResult.Token("id-token-ana"))
        runCurrent()

        assertTrue(viewModel.uiState.value.isLoading)
        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun showsNoErrorWhenCancelled() = runTest {
        val client = FakeGoogleAuthClient(succeeds = true)
        val viewModel = GoogleSignInViewModel(client)

        viewModel.onCredentialResult(GoogleCredentialResult.Cancelled)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNull(state.errorMessage)
        assertFalse(state.isLoading)
        assertFalse(state.signedIn)
        assertTrue(client.idTokens.isEmpty())
    }

    @Test
    fun clearsAnEarlierErrorWhenCancelled() = runTest {
        val client = FakeGoogleAuthClient(succeeds = true)
        val viewModel = GoogleSignInViewModel(client)
        viewModel.onCredentialResult(GoogleCredentialResult.Failed)
        advanceUntilIdle()
        assertEquals(R.string.google_auth_failed, viewModel.uiState.value.errorMessage)

        viewModel.onCredentialResult(GoogleCredentialResult.Cancelled)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNull(state.errorMessage)
        assertFalse(state.isLoading)
        assertFalse(state.signedIn)
    }

    @Test
    fun showsErrorWhenCredentialFails() = runTest {
        val client = FakeGoogleAuthClient(succeeds = true)
        val viewModel = GoogleSignInViewModel(client)

        viewModel.onCredentialResult(GoogleCredentialResult.Failed)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(R.string.google_auth_failed, state.errorMessage)
        assertFalse(state.isLoading)
        assertFalse(state.signedIn)
        assertTrue(client.idTokens.isEmpty())
    }

    @Test
    fun showsErrorWhenFirebaseFails() = runTest {
        val client = FakeGoogleAuthClient(succeeds = false)
        val viewModel = GoogleSignInViewModel(client)

        viewModel.onCredentialResult(GoogleCredentialResult.Token("id-token-ana"))
        advanceUntilIdle()

        assertEquals(listOf("id-token-ana"), client.idTokens)
        val state = viewModel.uiState.value
        assertEquals(R.string.google_auth_failed, state.errorMessage)
        assertFalse(state.isLoading)
        assertFalse(state.signedIn)
    }

    @Test
    fun clearsTheErrorOnTheNextAttempt() = runTest {
        val gate = CompletableDeferred<Unit>()
        val client = FakeGoogleAuthClient(succeeds = true, gate = gate)
        val viewModel = GoogleSignInViewModel(client)
        viewModel.onCredentialResult(GoogleCredentialResult.Failed)
        advanceUntilIdle()
        assertEquals(R.string.google_auth_failed, viewModel.uiState.value.errorMessage)

        viewModel.onCredentialResult(GoogleCredentialResult.Token("id-token-ana"))
        runCurrent()

        val state = viewModel.uiState.value
        assertTrue(state.isLoading)
        assertNull(state.errorMessage)
        gate.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun ignoresAResultWhileLoading() = runTest {
        val gate = CompletableDeferred<Unit>()
        val client = FakeGoogleAuthClient(succeeds = true, gate = gate)
        val viewModel = GoogleSignInViewModel(client)
        viewModel.onCredentialResult(GoogleCredentialResult.Token("id-token-first"))
        runCurrent()

        viewModel.onCredentialResult(GoogleCredentialResult.Token("id-token-second"))
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("id-token-first"), client.idTokens)
        assertTrue(viewModel.uiState.value.signedIn)
    }

    @Test
    fun resetsSignedInWhenHandled() = runTest {
        val client = FakeGoogleAuthClient(succeeds = true)
        val viewModel = GoogleSignInViewModel(client)
        viewModel.onCredentialResult(GoogleCredentialResult.Token("id-token-ana"))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.signedIn)

        viewModel.onSignedInHandled()

        assertFalse(viewModel.uiState.value.signedIn)
    }
}
