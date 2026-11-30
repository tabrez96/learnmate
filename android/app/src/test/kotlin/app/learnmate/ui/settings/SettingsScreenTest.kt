package app.learnmate.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.learnmate.data.settings.Appearance
import app.learnmate.ui.theme.LearnmateTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h1200dp-mdpi")
class SettingsScreenTest {
    @get:Rule val compose = createComposeRule()

    private fun show(
        state: SettingsUiState = sampleState(),
        onAppearance: (Appearance) -> Unit = {},
        onSendTest: () -> Unit = {},
        onBack: () -> Unit = {},
    ) = compose.setContent {
        LearnmateTheme {
            SettingsScreen(
                state,
                Appearance.MatchDevice,
                false,
                {},
                onAppearance,
                onBack,
                {},
                onSendTest,
                {},
                {},
                {},
                {},
                SettingsDialogActions(),
            )
        }
    }

    @Test
    fun navListsAllSevenSections() {
        show()
        // The label also appears as a card heading, so match the nav entry (first node).
        SettingsSection.entries.forEach { compose.onAllNodesWithTextFirst(it.label).assertIsDisplayed() }
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp-mdpi")
    fun tappingANavItemScrollsToItsSection() {
        show()
        compose.onAllNodesWithText("Delete data").onFirst().performClick()
        compose.onNodeWithTag("settings-section-DeleteData").assertIsDisplayed()
    }

    @Test
    fun tappingDarkChoosesDark() {
        var chosen: Appearance? = null
        show(onAppearance = { chosen = it })
        compose.onNodeWithText("Dark").performClick()
        assertEquals(Appearance.Dark, chosen)
    }

    @Test
    fun sendTestMessageIsForwarded() {
        var sent = false
        show(onSendTest = { sent = true })
        compose.onNodeWithText("Connected: @omars_parent").assertIsDisplayed()
        compose.onNodeWithText("Send a test message").performClick()
        assertEquals(true, sent)
    }

    @Test
    fun notConnectedOffersConnectTelegram() {
        show(sampleState(sampleFamily(telegram = false)))
        compose.onNodeWithText("Connect Telegram").assertIsDisplayed()
    }

    @Test
    fun fallbackStatusShowsSetAndDate() {
        show()
        compose.onNodeWithText("Set").assertIsDisplayed()
        compose.onNodeWithText("Force-ends a session after 3 wrong PINs. Set 2 November.").assertIsDisplayed()
    }

    @Test
    fun unsetFallbackDisablesChangeAndDelete() {
        show(sampleState(sampleFamily(fallback = false)))
        compose.onNodeWithText("Not set").assertIsDisplayed()
        compose.onNodeWithText("Change fallback password").assertIsNotEnabled()
        compose.onNodeWithText("Delete all of Omar's material and results").assertIsNotEnabled()
    }

    @Test
    fun codeDialogShowsTheCodeField() {
        show(sampleState(dialog = SettingsDialog.ChangePassword(useCode = true, codeSent = true)))
        compose.onNodeWithText("Code from Telegram").assertIsDisplayed()
        compose.onNodeWithText("Code sent to Telegram. It works once, for 10 minutes.").assertIsDisplayed()
    }

    @Test
    fun deleteDialogAsksForTheFallbackPassword() {
        show(sampleState(dialog = SettingsDialog.DeleteData()))
        compose.onNodeWithText("Fallback password").assertIsDisplayed()
        compose.onNodeWithText("Delete everything").assertIsNotEnabled()
    }

    @Test
    fun setupFirstWhenThereIsNoFamily() {
        show(sampleState(family = null))
        compose.onAllNodesWithTextFirst(SETUP_FIRST).assertIsDisplayed()
    }
}

private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextFirst(text: String) =
    onAllNodesWithText(text).onFirst()
