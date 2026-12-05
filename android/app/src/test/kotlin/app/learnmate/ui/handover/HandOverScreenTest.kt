package app.learnmate.ui.handover

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.learnmate.ui.theme.LearnmateTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h800dp-mdpi")
class HandOverScreenTest {
    @get:Rule val compose = createComposeRule()

    private var back = 0
    private var asked = 0
    private var confirmed = 0
    private var started = 0

    private fun show(state: HandOverUiState = sampleHandOver()) {
        compose.setContent {
            LearnmateTheme {
                HandOverScreen(state, false, {}, { back++ }, {}, { asked++ }, {}, { confirmed++ }, { started++ })
            }
        }
    }

    @Test
    fun showsPinDigits() {
        show()
        compose.onNodeWithContentDescription("Session PIN 4 8 2 7").assertIsDisplayed()
    }

    @Test
    fun hidePinMasksDigits() {
        show(sampleHandOver().copy(hidden = true))
        compose.onNodeWithContentDescription("Session PIN hidden").assertIsDisplayed()
        compose.onNodeWithText("Show PIN").assertIsDisplayed()
        compose.onNodeWithContentDescription("Session PIN 4 8 2 7").assertDoesNotExist()
    }

    @Test
    fun makeNewPinAsksFirst() {
        show()
        compose.onNodeWithText("Make a new PIN").performClick()
        assertEquals(1, asked)
        assertEquals(0, confirmed)
    }

    @Test
    fun confirmDialogOffersCancelAndConfirm() {
        show(sampleHandOver().copy(confirmOpen = true))
        compose.onNodeWithText("Make a new PIN?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").assertIsDisplayed()
        compose.onNodeWithText("Make a new PIN").performClick()
        assertEquals(1, confirmed)
    }

    @Test
    fun newPinStateShowsOkAlert() {
        show(sampleHandOver().copy(newPinMade = true, pin = "9153"))
        compose.onNodeWithText("New PIN made.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Session PIN 9 1 5 3").assertIsDisplayed()
    }

    @Test
    fun telegramWarningReplacesLine() {
        show(sampleHandOver().copy(telegramConnected = false))
        compose.onNodeWithText(TELEGRAM_WARNING).assertIsDisplayed()
        compose.onNodeWithText("PIN sent to your Telegram too", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Start session and hand over").assertIsEnabled()
    }

    @Test
    fun telegramWarningDoesNotClaimThePinWasSent() {
        show(sampleHandOver().copy(telegramConnected = false, newPinMade = true, pin = "9153"))
        compose.onNodeWithText("The old one no longer works. Note the new one now.").assertIsDisplayed()
        compose.onNodeWithText(NEW_PIN_TEXT).assertDoesNotExist()
    }

    @Test
    fun eightDigitPinFitsEveryDigit() {
        show(sampleHandOver().copy(pin = "12345678"))
        compose.onNodeWithContentDescription("Session PIN 1 2 3 4 5 6 7 8").assertIsDisplayed()
        val tiles = compose.onAllNodesWithTag("pinDigit", useUnmergedTree = true)
        tiles.assertCountEquals(8)
        // The last tile gets a real share of the row, not the leftover sliver.
        tiles[7].assertWidthIsAtLeast(40.dp)
    }

    @Test
    fun startCallsOnStart() {
        show()
        compose.onNodeWithText("Start session and hand over").performClick()
        assertEquals(1, started)
    }

    @Test
    fun changeCallsOnBack() {
        show()
        compose.onNodeWithText("Change").performClick()
        assertEquals(1, back)
    }
}
