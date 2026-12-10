package app.learnmate.ui.gradedtest

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.learnmate.session.gradedtest.TestUiState
import app.learnmate.ui.theme.LearnmateTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h800dp-mdpi")
class TestScreenTest {
    @get:Rule val compose = createComposeRule()

    private val selected = mutableListOf<Int>()
    private var checks = 0
    private var nexts = 0
    private var retries = 0

    private var cancels = 0

    private fun show(
        state: TestUiState,
        cancellable: Boolean = false,
    ) {
        compose.setContent {
            LearnmateTheme(darkTheme = false, compact = false) {
                TestScreen(
                    state = state,
                    dark = false,
                    elapsedMinutes = 29,
                    onDarkChange = {},
                    onSelect = { selected += it },
                    onCheck = { checks++ },
                    onNext = { nexts++ },
                    onDismissError = {},
                    onRetry = { retries++ },
                    onCancel = if (cancellable) ({ cancels++ }) else null,
                )
            }
        }
    }

    @Test
    fun `shows chip, question label and points`() {
        show(testMainSample())
        compose.onNodeWithText("Daily test").assertIsDisplayed()
        compose.onNodeWithText("Question 3 of 5").assertIsDisplayed()
        compose.onNodeWithText("⭐ 40 points so far").assertIsDisplayed()
        compose.onNodeWithText("What does a plant take in to make its food?").assertIsDisplayed()
    }

    @Test
    fun `chip follows the test kind`() {
        show(testMainSample("test_only"))
        compose.onNodeWithText("Test only").assertIsDisplayed()
    }

    @Test
    fun `feedback names right and wrong in text`() {
        show(testFeedbackSample)
        compose.onNodeWithText("Correct!").assertIsDisplayed()
        compose.onNodeWithText("Your answer").assertIsDisplayed()
        compose.onNodeWithText("From: Science notes, p.33", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Not quite, and that's okay.", substring = true).assertIsDisplayed()
    }

    @Test
    fun `check is disabled until an option is picked`() {
        show(testMainSample().copy(selected = null))
        compose.onNodeWithText("Check answer").assertIsNotEnabled()
        compose.onNodeWithText("Sunlight and soil", substring = true).performClick()
        assertEquals(listOf(2), selected)
    }

    @Test
    fun `check answer calls onCheck when a pick exists`() {
        show(testMainSample())
        compose.onNodeWithText("Check answer").assertIsEnabled().performClick()
        assertEquals(1, checks)
    }

    @Test
    fun `next question calls onNext`() {
        show(testFeedbackSample)
        compose.onNodeWithText("Next question").performClick()
        assertEquals(1, nexts)
    }

    @Test
    fun `failed bonus load offers a way back to the results`() {
        show(testFailedSample, cancellable = true)
        compose.onNodeWithText("Back to results").performClick()
        assertEquals(1, cancels)
    }

    @Test
    fun `failed graded load has no way back`() {
        show(testFailedSample)
        compose.onNodeWithText("Back to results").assertDoesNotExist()
    }

    @Test
    fun `answer error on a bonus offers a way back to the results`() {
        show(testMainSample().copy(error = "Can't reach the server."), cancellable = true)
        compose.onNodeWithText("Back to results").performClick()
        assertEquals(1, cancels)
    }

    @Test
    fun `answer error on a graded test has no way back`() {
        show(testMainSample().copy(error = "Can't reach the server."))
        compose.onNodeWithText("Dismiss").assertIsDisplayed()
        compose.onNodeWithText("Back to results").assertDoesNotExist()
    }

    @Test
    fun `failed load offers try again`() {
        show(testFailedSample)
        compose.onNodeWithText("Can't reach the server.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun `no mentor and no back link`() {
        show(testMainSample())
        listOf("Mentor", "Ask your mentor", "Back").forEach { compose.onNodeWithText(it, substring = true).assertDoesNotExist() }
    }
}
