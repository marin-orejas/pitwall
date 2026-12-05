package hr.foi.pitwall

import hr.foi.pitwall.core.domain.AuthSession
import hr.foi.pitwall.core.domain.UserProfile
import hr.foi.pitwall.core.domain.UserRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SessionViewModelTest {
    private val profile = UserProfile(email = "ana@example.com", displayName = "Ana")

    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    private class FakeAuthSession(var signedIn: Boolean) : AuthSession {
        override fun isSignedIn(): Boolean = signedIn

        override fun signOut() {
            signedIn = false
        }
    }

    private class FakeUserRepository(var result: Result<UserProfile>) : UserRepository {
        override suspend fun getMe(): Result<UserProfile> = result
    }

    @Test
    fun showsSignInWhenSignedOut() = runTest {
        val session = FakeAuthSession(signedIn = false)
        val repository = FakeUserRepository(Result.success(profile))

        val viewModel = SessionViewModel(session, repository)
        advanceUntilIdle()

        assertEquals(SessionUiState.SignedOut(errorMessage = null), viewModel.uiState.value)
    }

    @Test
    fun opensHomeWhenAlreadySignedIn() = runTest {
        val session = FakeAuthSession(signedIn = true)
        val repository = FakeUserRepository(Result.success(profile))

        val viewModel = SessionViewModel(session, repository)
        advanceUntilIdle()

        assertEquals(SessionUiState.SignedIn(profile), viewModel.uiState.value)
    }

    @Test
    fun opensHomeAfterSignIn() = runTest {
        val session = FakeAuthSession(signedIn = false)
        val repository = FakeUserRepository(Result.success(profile))
        val viewModel = SessionViewModel(session, repository)
        advanceUntilIdle()
        session.signedIn = true

        viewModel.onSignedIn()
        advanceUntilIdle()

        assertEquals(SessionUiState.SignedIn(profile), viewModel.uiState.value)
    }

    @Test
    fun signsOutAndShowsErrorWhenApiMeFails() = runTest {
        val session = FakeAuthSession(signedIn = false)
        val repository = FakeUserRepository(Result.failure(IOException("no network")))
        val viewModel = SessionViewModel(session, repository)
        advanceUntilIdle()
        session.signedIn = true

        viewModel.onSignedIn()
        advanceUntilIdle()

        assertEquals(SessionUiState.SignedOut(errorMessage = R.string.sign_in_failed), viewModel.uiState.value)
        assertFalse(session.signedIn)
    }

    @Test
    fun signsOutAndShowsErrorWhenApiMeFailsAtStart() = runTest {
        val session = FakeAuthSession(signedIn = true)
        val repository = FakeUserRepository(Result.failure(IOException("no network")))

        val viewModel = SessionViewModel(session, repository)
        advanceUntilIdle()

        assertEquals(SessionUiState.SignedOut(errorMessage = R.string.sign_in_failed), viewModel.uiState.value)
        assertFalse(session.signedIn)
    }
}
