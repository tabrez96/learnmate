package app.learnmate.ui.endsession

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import app.learnmate.domain.MISSED_TEST_NOTE
import app.learnmate.session.end.EndSessionUiState
import app.learnmate.ui.theme.LearnmateTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneOffset

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h800dp-mdpi")
class EndSessionScreenTest {
    @get:Rule val compose = createComposeRule()

    private val digits = mutableListOf<Int>()
    private var deletes = 0
    private var homes = 0
    private var fallbackOpened = 0

    private fun show(state: EndSessionUiState) {
        compose.setContent {
            LearnmateTheme(darkTheme = false, compact = false) {
                EndSessionScreen(
                    state = state,
                    dark = false,
                    elapsedMinutes = 36,
                    now = sampleNow,
                    onDarkChange = {},
                    onDigit = { digits += it },
                    onDelete = { deletes++ },
                    onResend = {},
                    onKeepStudying = {},
                    onOpenFallback = { fallbackOpened++ },
                    onBackToPad = {},
                    onPassword = {},
                    onForceEnd = {},
                    onHome = { homes++ },
                    onSettings = {},
                    zone = ZoneOffset.UTC,
                )
            }
        }
    }

    @Test
    fun `focus starts on the PIN pad and typed keys enter digits`() {
        show(mainSample)
        compose.onNodeWithTag("pinPad").assertIsFocused()
        compose.onNodeWithTag("pinPad").performKeyInput {
            pressKey(Key.Five)
            pressKey(Key.NumPad7)
            pressKey(Key.Backspace)
        }
        assertEquals(listOf(5, 7), digits)
        assertEquals(1, deletes)
    }

    @Test
    fun `focus starts on the password field in the fallback state`() {
        show(fallbackSample)
        compose.onNodeWithTag("fallbackPassword").assertIsFocused()
    }

    @Test
    fun `fallback link is hidden before 3 wrong PINs and shown after`() {
        show(mainSample)
        compose.onNodeWithText("PIN not working? Use the fallback password").assertDoesNotExist()
    }

    @Test
    fun `fallback link is shown after 3 wrong PINs and opens the fallback`() {
        show(wrongPinSample)
        compose.onNodeWithText("PIN not working? Use the fallback password").performClick()
        assertEquals(1, fallbackOpened)
    }

    @Test
    fun `missed test note shows when testMissed`() {
        show(missedNoteSample)
        compose.onNodeWithText(MISSED_TEST_NOTE).assertIsDisplayed()
    }

    @Test
    fun `no missed test note otherwise`() {
        show(mainSample)
        compose.onNodeWithText(MISSED_TEST_NOTE).assertDoesNotExist()
    }

    @Test
    fun `locked pad shows the countdown and keeps the fallback link`() {
        show(lockedSample)
        compose.onNodeWithText("Too many wrong tries.").assertIsDisplayed()
        compose.onNodeWithText("PIN not working? Use the fallback password").assertIsDisplayed()
    }

    @Test
    fun `force end stays off until a password is typed`() {
        show(fallbackSample.copy(password = ""))
        compose.onNodeWithText("Force end session").assertIsNotEnabled()
    }

    @Test
    fun `back to home calls onHome`() {
        show(endedSample)
        compose.onNodeWithText("Back to home").performClick()
        assertEquals(1, homes)
        compose.onNodeWithText("Well done, Omar!").assertIsDisplayed()
        compose.onNodeWithText("Summary sent to Telegram.").assertIsDisplayed()
    }

    @Test
    fun `keep studying is off while a check is running`() {
        show(mainSample.copy(busy = true))
        compose.onNodeWithText("Keep studying").assertIsNotEnabled()
    }
}
