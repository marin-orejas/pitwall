package hr.foi.pitwall.feature.leagues

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import hr.foi.pitwall.core.domain.League
import hr.foi.pitwall.core.ui.R as UiR
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class LeaguesScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val office = League(1, "Ured", "ABCD2345")
    private val family = League(2, "Obitelj", "WXYZ6789")

    private fun setScreen(
        state: LeaguesUiState,
        onRetry: () -> Unit = {},
        onLeagueClick: (Int) -> Unit = {},
        onShare: (League) -> Unit = {},
        onOpenCreate: () -> Unit = {},
        onCloseCreate: () -> Unit = {},
        onCreate: (String) -> Unit = {},
        onOpenJoin: () -> Unit = {},
        onCloseJoin: () -> Unit = {},
        onJoin: (String) -> Unit = {},
    ) {
        composeRule.setContent {
            LeaguesScreen(
                uiState = state,
                onRetry = onRetry,
                onLeagueClick = onLeagueClick,
                onShare = onShare,
                onOpenCreate = onOpenCreate,
                onCloseCreate = onCloseCreate,
                onCreate = onCreate,
                onOpenJoin = onOpenJoin,
                onCloseJoin = onCloseJoin,
                onJoin = onJoin,
            )
        }
    }

    private fun text(id: Int, vararg args: Any) = composeRule.onNodeWithText(context.getString(id, *args))

    @Test
    fun showsEveryLeagueWithItsInviteCode() {
        setScreen(LeaguesUiState.Success(listOf(office, family)))

        composeRule.onNodeWithText("Ured").assertIsDisplayed()
        text(R.string.leagues_invite_code, "ABCD2345").assertIsDisplayed()
        composeRule.onNodeWithText("Obitelj").assertIsDisplayed()
        text(R.string.leagues_invite_code, "WXYZ6789").assertIsDisplayed()
    }

    @Test
    fun opensTheClickedLeague() {
        val opened = mutableListOf<Int>()
        setScreen(LeaguesUiState.Success(listOf(office, family)), onLeagueClick = { opened += it })

        composeRule.onNodeWithText("Obitelj").performClick()

        assertEquals(listOf(2), opened)
    }

    @Test
    fun offersToCreateTheFirstLeague() {
        var opened = false
        setScreen(LeaguesUiState.Success(emptyList()), onOpenCreate = { opened = true })

        text(R.string.leagues_empty).assertIsDisplayed()
        text(R.string.leagues_create).performClick()

        assertEquals(true, opened)
    }

    @Test
    fun sendsTheEnteredName() {
        val names = mutableListOf<String>()
        setScreen(LeaguesUiState.Success(emptyList(), CreateStatus.Open), onCreate = { names += it })

        text(R.string.leagues_name).performTextInput("Faks")
        text(R.string.leagues_confirm_create).performClick()

        assertEquals(listOf("Faks"), names)
    }

    @Test
    fun showsTheErrorForABlankName() {
        setScreen(LeaguesUiState.Success(emptyList(), CreateStatus.BlankName))

        text(R.string.leagues_name_blank).assertIsDisplayed()
    }

    @Test
    fun showsThatCreatingFailed() {
        setScreen(LeaguesUiState.Success(emptyList(), CreateStatus.Failed))

        text(R.string.leagues_create_failed).assertIsDisplayed()
    }

    @Test
    fun closesTheFormOnCancel() {
        var closed = false
        setScreen(LeaguesUiState.Success(emptyList(), CreateStatus.Open), onCloseCreate = { closed = true })

        text(R.string.leagues_cancel).performClick()

        assertEquals(true, closed)
    }

    @Test
    fun offersToJoinALeague() {
        var opened = false
        setScreen(LeaguesUiState.Success(listOf(office)), onOpenJoin = { opened = true })

        text(R.string.leagues_join).performClick()

        assertEquals(true, opened)
    }

    @Test
    fun sendsThePastedCodeWithoutLeadingSpaces() {
        val codes = mutableListOf<String>()
        setScreen(LeaguesUiState.Success(emptyList(), joinStatus = JoinStatus.Open), onJoin = { codes += it })

        text(R.string.leagues_code).performTextInput("  WXYZ6789")
        text(R.string.leagues_confirm_join).performClick()

        assertEquals(listOf("WXYZ6789"), codes)
    }

    @Test
    fun showsThatTheCodeIsUnknown() {
        setScreen(LeaguesUiState.Success(emptyList(), joinStatus = JoinStatus.NotFound))

        text(R.string.leagues_code_unknown).assertIsDisplayed()
    }

    @Test
    fun showsThatTheUserIsAlreadyAMember() {
        setScreen(LeaguesUiState.Success(listOf(office), joinStatus = JoinStatus.AlreadyMember))

        text(R.string.leagues_already_member).assertIsDisplayed()
    }

    @Test
    fun showsThatJoiningFailed() {
        setScreen(LeaguesUiState.Success(emptyList(), joinStatus = JoinStatus.Failed))

        text(R.string.leagues_join_failed).assertIsDisplayed()
    }

    @Test
    fun closesTheJoinFormOnCancel() {
        var closed = false
        setScreen(LeaguesUiState.Success(emptyList(), joinStatus = JoinStatus.Open), onCloseJoin = { closed = true })

        text(R.string.leagues_cancel).performClick()

        assertEquals(true, closed)
    }

    @Test
    fun showsErrorWithRetry() {
        var retried = false
        setScreen(LeaguesUiState.Error, onRetry = { retried = true })

        text(UiR.string.ui_load_failed).assertIsDisplayed()
        text(UiR.string.ui_retry).performClick()

        assertEquals(true, retried)
    }

    @Test
    fun sharesTheClickedLeague() {
        val shared = mutableListOf<League>()
        setScreen(LeaguesUiState.Success(listOf(office)), onShare = { shared += it })

        text(R.string.leagues_share).performClick()

        assertEquals(listOf(office), shared)
    }

    @Test
    fun shareIntentOpensTheAndroidMenuWithTheInviteCode() {
        val chooser = shareIntent(context, office)
        val send = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)

        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        assertEquals(Intent.ACTION_SEND, send?.action)
        assertEquals("text/plain", send?.type)
        assertEquals(
            context.getString(R.string.leagues_share_text, "Ured", "ABCD2345"),
            send?.getStringExtra(Intent.EXTRA_TEXT),
        )
    }
}
