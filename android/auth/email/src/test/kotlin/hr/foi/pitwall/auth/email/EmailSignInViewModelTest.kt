package hr.foi.pitwall.auth.email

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
class EmailSignInViewModelTest {
    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private data class Call(val action: String, val email: String, val password: String)

    private class FakeEmailAuthClient(
        private val result: EmailAuthResult,
        private val gate: CompletableDeferred<Unit>? = null,
    ) : EmailAuthClient {
        val calls = mutableListOf<Call>()

        override suspend fun signIn(email: String, password: String): EmailAuthResult {
            calls += Call("signIn", email, password)
            gate?.await()
            return result
        }

        override suspend fun register(email: String, password: String): EmailAuthResult {
            calls += Call("register", email, password)
            gate?.await()
            return result
        }
    }

    private fun viewModelWith(client: EmailAuthClient, email: String, password: String): EmailSignInViewModel {
        val viewModel = EmailSignInViewModel(client)
        viewModel.onEmailChange(email)
        viewModel.onPasswordChange(password)
        return viewModel
    }

    @Test
    fun registersNewAccountAndReportsSignIn() = runTest {
        val client = FakeEmailAuthClient(EmailAuthResult.Success)
        val viewModel = viewModelWith(client, " nova@example.com ", "tajna123")

        viewModel.register()
        advanceUntilIdle()

        assertEquals(listOf(Call("register", "nova@example.com", "tajna123")), client.calls)
        val state = viewModel.uiState.value
        assertTrue(state.signedIn)
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
    }

    @Test
    fun signsInWithCorrectPassword() = runTest {
        val client = FakeEmailAuthClient(EmailAuthResult.Success)
        val viewModel = viewModelWith(client, "ana@example.com", "tajna123")

        viewModel.signIn()
        advanceUntilIdle()

        assertEquals(listOf(Call("signIn", "ana@example.com", "tajna123")), client.calls)
        val state = viewModel.uiState.value
        assertTrue(state.signedIn)
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
    }

    @Test
    fun showsLoadingWhileRequestRuns() = runTest {
        val gate = CompletableDeferred<Unit>()
        val client = FakeEmailAuthClient(EmailAuthResult.Success, gate)
        val viewModel = viewModelWith(client, "ana@example.com", "tajna123")

        viewModel.signIn()
        runCurrent()

        assertTrue(viewModel.uiState.value.isLoading)
        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun showsErrorForWrongPassword() = runTest {
        val client = FakeEmailAuthClient(EmailAuthResult.InvalidCredentials)
        val viewModel = viewModelWith(client, "ana@example.com", "kriva123")

        viewModel.signIn()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(R.string.email_auth_invalid_credentials, state.errorMessage)
        assertFalse(state.signedIn)
        assertFalse(state.isLoading)
    }

    @Test
    fun showsErrorWhenAccountExists() = runTest {
        val client = FakeEmailAuthClient(EmailAuthResult.EmailAlreadyInUse)
        val viewModel = viewModelWith(client, "ana@example.com", "tajna123")

        viewModel.register()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(R.string.email_auth_account_exists, state.errorMessage)
        assertFalse(state.signedIn)
        assertFalse(state.isLoading)
    }

    @Test
    fun rejectsInvalidEmailWithoutRequest() = runTest {
        val client = FakeEmailAuthClient(EmailAuthResult.Success)
        val viewModel = viewModelWith(client, "ana@example", "tajna123")

        viewModel.signIn()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(R.string.email_auth_invalid_email, state.emailError)
        assertNull(state.passwordError)
        assertFalse(state.signedIn)
        assertTrue(client.calls.isEmpty())
    }

    @Test
    fun rejectsShortPasswordWithoutRequest() = runTest {
        val client = FakeEmailAuthClient(EmailAuthResult.Success)
        val viewModel = viewModelWith(client, "ana@example.com", "12345")

        viewModel.register()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(R.string.email_auth_password_too_short, state.passwordError)
        assertNull(state.emailError)
        assertFalse(state.signedIn)
        assertTrue(client.calls.isEmpty())
    }

    @Test
    fun showsBothFieldErrorsAtOnce() = runTest {
        val client = FakeEmailAuthClient(EmailAuthResult.Success)
        val viewModel = viewModelWith(client, "ana", "123")

        viewModel.signIn()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(R.string.email_auth_invalid_email, state.emailError)
        assertEquals(R.string.email_auth_password_too_short, state.passwordError)
        assertTrue(client.calls.isEmpty())
    }

    @Test
    fun clearsFieldErrorsWhenFieldsChange() = runTest {
        val client = FakeEmailAuthClient(EmailAuthResult.Success)
        val viewModel = viewModelWith(client, "ana", "123")
        viewModel.signIn()
        advanceUntilIdle()

        viewModel.onEmailChange("ana@example.com")
        viewModel.onPasswordChange("tajna123")

        val state = viewModel.uiState.value
        assertEquals("ana@example.com", state.email)
        assertEquals("tajna123", state.password)
        assertNull(state.emailError)
        assertNull(state.passwordError)
    }

    @Test
    fun showsGeneralErrorWhenSignInFails() = runTest {
        val client = FakeEmailAuthClient(EmailAuthResult.Failed)
        val viewModel = viewModelWith(client, "ana@example.com", "tajna123")

        viewModel.signIn()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(R.string.email_auth_failed, state.errorMessage)
        assertFalse(state.signedIn)
        assertFalse(state.isLoading)
    }

    @Test
    fun showsPasswordErrorWhenPasswordIsWeak() = runTest {
        val client = FakeEmailAuthClient(EmailAuthResult.WeakPassword)
        val viewModel = viewModelWith(client, "nova@example.com", "aaaaaa")

        viewModel.register()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(R.string.email_auth_weak_password, state.passwordError)
        assertFalse(state.signedIn)
        assertFalse(state.isLoading)
    }

    @Test
    fun clearsSignedInAfterItIsHandled() = runTest {
        val client = FakeEmailAuthClient(EmailAuthResult.Success)
        val viewModel = viewModelWith(client, "ana@example.com", "tajna123")
        viewModel.signIn()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.signedIn)

        viewModel.onSignedInHandled()

        assertFalse(viewModel.uiState.value.signedIn)
    }
}
