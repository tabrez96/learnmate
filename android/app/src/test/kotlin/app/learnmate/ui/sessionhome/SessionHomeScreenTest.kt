package app.learnmate.ui.sessionhome

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.learnmate.domain.PrimaryAction
import app.learnmate.session.home.SessionHomeUiState
import app.learnmate.ui.theme.LearnmateTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h800dp-mdpi")
class SessionHomeScreenTest {
    @get:Rule val compose = createComposeRule()

    private val primary = mutableListOf<PrimaryAction>()
    private var done = 0
    private var challenges = 0
    private val selected = mutableListOf<Int>()

    private fun show(state: SessionHomeUiState) {
        compose.setContent {
            LearnmateTheme(darkTheme = false, compact = false) {
                SessionHomeScreen(
                    state = state,
                    dark = false,
                    elapsedMinutes = 24,
                    today = LocalDate.of(2026, 12, 7),
                    onDarkChange = {},
                    onPrimary = { primary += it },
                    onChallenge = { challenges++ },
                    onDone = { done++ },
                    onSelect = { selected += it },
                    onCheck = {},
                    onNext = {},
                    onDismissQuiz = {},
                    onDismissError = {},
                    onRetry = {},
                )
            }
        }
    }

    @Test
    fun `primary button continues the lesson`() {
        show(mainSample)
        compose.onNodeWithText("Continue the lesson").performClick()
        assertEquals(listOf(PrimaryAction.Lesson), primary)
        compose.onNodeWithText("Session on · 24 min").assertIsDisplayed()
    }

    @Test
    fun `primary labels for recap and surprise`() {
        show(recapSample)
        compose.onNodeWithText("Continue the recap").assertIsDisplayed()
        compose.onNodeWithText("Recap: Fractions and decimals").assertIsDisplayed()
    }

    @Test
    fun `im done asks a parent`() {
        show(mainSample)
        compose.onNodeWithText("I'm done: ask a parent to end").performClick()
        assertEquals(1, done)
    }

    @Test
    fun `done step shows its points and stats show`() {
        show(mainSample)
        compose.onNodeWithText("+10").assertIsDisplayed()
        compose.onNodeWithText("740").assertIsDisplayed()
        compose.onNodeWithText("Level 4 · Explorer").assertIsDisplayed()
        compose.onNodeWithText("Hi Omar! Ready to learn?").assertIsDisplayed()
    }

    @Test
    fun `test only chip shows only for test only`() {
        show(testOnlySample)
        compose.onNodeWithText("Test only").assertIsDisplayed()
        compose.onNodeWithText("Start the test").assertIsDisplayed()
        compose.onNodeWithText("10 questions from 2 chapters").assertIsDisplayed()
    }

    @Test
    fun `no test only chip on a normal day`() {
        show(mainSample)
        compose.onNodeWithText("Test only").assertDoesNotExist()
    }

    @Test
    fun `surprise banner shows`() {
        show(surpriseSample)
        compose.onNodeWithText("Surprise test!", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Your Science exam is next Monday", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Start the surprise test").assertIsDisplayed()
    }

    @Test
    fun `challenge card starts the challenge until it is played`() {
        show(mainSample)
        compose.onNodeWithTag("challenge-card").assertIsEnabled().performClick()
        assertEquals(1, challenges)
    }

    @Test
    fun `played challenge is disabled and shows its points`() {
        show(mainSample.copy(challengeResult = 10))
        compose.onNodeWithText("Challenge done: +10 points.").assertIsDisplayed()
        compose.onNodeWithTag("challenge-card").assertIsNotEnabled()
    }

    @Test
    fun `quiz dialog needs an option before checking`() {
        show(quizStartSample)
        compose.onNodeWithText("Question 1 of 3").assertIsDisplayed()
        compose.onNodeWithText("Check answer").assertIsNotEnabled()
        compose.onNodeWithText("Carbon dioxide").performClick()
        assertEquals(listOf(1), selected)
    }

    @Test
    fun `quiz feedback shows next question`() {
        show(quizSample)
        compose.onNodeWithText("Correct! +10").assertIsDisplayed()
        compose.onNodeWithText("Next question").assertIsDisplayed()
    }

    @Test
    fun `loading and error without a plan`() {
        show(SessionHomeUiState(loading = false, error = "Can't reach the server"))
        compose.onNodeWithText("Can't reach the server").assertIsDisplayed()
        compose.onNodeWithText("Try again").assertIsDisplayed()
    }
}
