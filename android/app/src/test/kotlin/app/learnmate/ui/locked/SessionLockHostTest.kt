package app.learnmate.ui.locked

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import app.learnmate.domain.PinPadState
import app.learnmate.session.InactivityPhase
import app.learnmate.session.locked.UnlockUiState
import app.learnmate.session.locked.warningBody
import app.learnmate.ui.theme.LearnmateTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h800dp-mdpi")
class SessionLockHostTest {
    @get:Rule val compose = createComposeRule()

    private var keepGoing = 0
    private var phase by mutableStateOf(InactivityPhase.Warning)
    private var seconds by mutableIntStateOf(60)

    private fun showHost(content: @androidx.compose.runtime.Composable () -> Unit = { Text("Underneath") }) {
        compose.setContent {
            LearnmateTheme(darkTheme = false, compact = false) {
                SessionLockHost(
                    phase = phase,
                    warning = { InactivityWarning(seconds, reduceMotion = true) { keepGoing++ } },
                    warningTitle = "Still there, Omar?",
                    onKeepGoing = { keepGoing++ },
                    locked = { Text("Locked screen") },
                    content = content,
                )
            }
        }
    }

    @Test
    fun `warning shows title and focuses keep going`() {
        showHost()
        compose.onNodeWithTag("keepGoing").assertIsFocused()
        compose
            .onNode(SemanticsMatcher("pane title") { it.config.getOrNull(SemanticsProperties.PaneTitle) == "Still there, Omar?" })
            .assertExists()
    }

    @Test
    fun `keep going and scrim tap call onKeepGoing`() {
        showHost()
        compose.onNodeWithTag("keepGoing").performClick()
        assertEquals(1, keepGoing)
        compose.onRoot().performTouchInput { click(Offset(10f, 10f)) }
        assertTrue(keepGoing >= 2)
    }

    @Test
    fun `countdown announced once`() {
        showHost()
        seconds = 45
        compose.waitForIdle()
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf(warningBody(60)))).assertExists()
        compose.onAllNodesWithText("0:45").assertCountEquals(0)
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)).assertCountEquals(0)
    }

    @Test
    fun `ring snaps under reduced motion`() {
        assertTrue(ringAnimationSpec(true) is SnapSpec)
        assertTrue(ringAnimationSpec(false) is TweenSpec)
    }

    @Test
    fun `locked hides content from semantics and keeps it composed`() {
        phase = InactivityPhase.Active
        showHost {
            Column {
                var count by remember { mutableIntStateOf(0) }
                Text("Count $count", Modifier.testTag("counter"))
                Text("Add", Modifier.clickable { count++ })
            }
        }
        compose.onNodeWithText("Add").performClick()
        compose.onNodeWithText("Count 1").assertExists()
        phase = InactivityPhase.Locked
        compose.waitForIdle()
        compose.onNodeWithText("Count 1").assertDoesNotExist()
        compose.onNodeWithText("Locked screen").assertExists()
        phase = InactivityPhase.Active
        compose.waitForIdle()
        compose.onNodeWithText("Count 1").assertExists()
    }

    @Test
    fun `tab while locked never focuses the content underneath`() {
        phase = InactivityPhase.Locked
        showHost { Box(Modifier.size(40.dp).testTag("field").focusable()) }
        compose.waitForIdle()
        compose.onRoot().performKeyInput { pressKey(Key.Tab) }
        compose.onNodeWithTag("field", useUnmergedTree = true).assertIsNotFocused()
    }

    private val digits = mutableListOf<Int>()
    private var fallbacks = 0
    private var ends = 0

    private fun showLocked(state: UnlockUiState) {
        compose.setContent {
            LearnmateTheme(darkTheme = false, compact = false) {
                SessionLockedScreen(
                    state,
                    "Omar",
                    "19:12",
                    "Lesson with your mentor · step 4 of 6",
                    31,
                    false,
                    Instant.parse("2026-01-01T19:12:00Z"),
                    {},
                    { digits += it },
                    {},
                    {},
                    { fallbacks++ },
                    { ends++ },
                )
            }
        }
    }

    @Test
    fun `typed digits go to the pad`() {
        showLocked(UnlockUiState())
        compose.onNodeWithTag("unlockPad").assertIsFocused()
        compose.onNodeWithTag("unlockPad").performKeyInput { pressKey(Key.Four) }
        assertEquals(listOf(4), digits)
    }

    @Test
    fun `fallback link only after fallbackAvailable`() {
        showLocked(UnlockUiState())
        compose.onNodeWithText("PIN not working? Use the fallback password").assertDoesNotExist()
    }

    @Test
    fun `fallback link opens the fallback`() {
        showLocked(UnlockUiState(pad = PinPadState(fallbackAvailable = true)))
        compose.onNodeWithText("PIN not working? Use the fallback password").performClick()
        assertEquals(1, fallbacks)
    }

    @Test
    fun `end instead calls onEndInstead`() {
        showLocked(UnlockUiState())
        compose.onNodeWithText("End the session instead").performClick()
        assertEquals(1, ends)
    }
}
