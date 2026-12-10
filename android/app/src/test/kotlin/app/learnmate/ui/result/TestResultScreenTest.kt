package app.learnmate.ui.result

import androidx.compose.animation.core.SnapSpec
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.learnmate.session.result.TestResultUiState
import app.learnmate.ui.theme.LearnmateTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h800dp-mdpi")
class TestResultScreenTest {
    @get:Rule val compose = createComposeRule()

    private var finishes = 0
    private var bonuses = 0
    private var retries = 0

    private fun show(
        state: TestResultUiState,
        reduceMotion: Boolean = true,
    ) {
        compose.setContent {
            LearnmateTheme(darkTheme = false, compact = false) {
                TestResultScreen(state, false, 34, reduceMotion, {}, { finishes++ }, { bonuses++ }, { retries++ })
            }
        }
    }

    @Test
    fun `finish and bonus buttons call back`() {
        show(resultMainSample())
        compose.onNodeWithText("Finish: ask a parent to end").performClick()
        compose.onNodeWithText("Keep studying: bonus challenge").performClick()
        assertEquals(1, finishes)
        assertEquals(1, bonuses)
    }

    @Test
    fun `bonus button is gone once the bonus is done and its points show`() {
        val bonus = doneTest(kind = "bonus", wrongCount = 0).copy(id = 30, pointsSoFar = 30, result = null)
        show(resultMainSample().copy(bonus = bonus))
        compose.onNodeWithText("Keep studying: bonus challenge").assertDoesNotExist()
        compose.onNodeWithText("Bonus challenge done: +30 points.").assertIsDisplayed()
        compose.onNodeWithText("Finish: ask a parent to end").assertIsDisplayed()
    }

    @Test
    fun `main state shows the score, review and badge`() {
        show(resultMainSample())
        compose.onNodeWithText("80%").assertIsDisplayed()
        compose.onNodeWithText("B · 4 of 5 right").assertIsDisplayed()
        compose.onNodeWithText("Great work, Omar!").assertIsDisplayed()
        compose.onNodeWithText("One to review").assertIsDisplayed()
        compose.onNodeWithText("Right answer: Carbon dioxide and water").assertIsDisplayed()
        compose.onNodeWithText("From: Science notes, p.33").assertIsDisplayed()
        compose.onNodeWithText("New badge: 7-day streak").assertIsDisplayed()
        compose.onNodeWithText("Grade sent to your parent's Telegram.").assertIsDisplayed()
    }

    @Test
    fun `perfect score replaces the review list`() {
        show(resultMainSample(wrongCount = 0, newBadge = null))
        compose.onNodeWithText("Perfect score!").assertIsDisplayed()
        compose.onNodeWithText("One to review").assertDoesNotExist()
    }

    @Test
    fun `retrying shows the offline copy`() {
        show(resultMainSample(delivery = "retrying"))
        compose
            .onNodeWithText("Grade saved. Telegram isn't reachable right now. Learnmate keeps trying and sends it as soon as it can.")
            .assertIsDisplayed()
    }

    @Test
    fun `no grade message shows no Telegram line`() {
        show(resultMainSample(delivery = null))
        compose.onNodeWithText("Grade sent to your parent's Telegram.").assertDoesNotExist()
    }

    @Test
    fun `reduced motion shows the final score on the first frame`() {
        compose.mainClock.autoAdvance = false
        show(resultMainSample(), reduceMotion = true)
        compose.onNodeWithText("80%").assertIsDisplayed()
    }

    @Test
    fun `motion counts up from zero`() {
        compose.mainClock.autoAdvance = false
        show(resultMainSample(), reduceMotion = false)
        compose.onNodeWithText("0%").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithText("80%").assertIsDisplayed()
    }

    @Test
    fun `reduced motion snaps`() {
        assertTrue(celebrationSpec(true) is SnapSpec)
        assertTrue(celebrationSpec(false) !is SnapSpec)
    }

    @Test
    fun `error without a test offers a retry`() {
        show(TestResultUiState(error = "Can't reach the server."))
        compose.onNodeWithText("Can't reach the server.").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(1, retries)
        compose.onNodeWithText("Finish: ask a parent to end").performClick()
        assertEquals(1, finishes)
    }
}
