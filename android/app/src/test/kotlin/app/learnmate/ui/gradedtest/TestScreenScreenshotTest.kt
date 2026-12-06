package app.learnmate.ui.gradedtest

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.learnmate.session.gradedtest.TestUiState
import app.learnmate.ui.theme.LearnmateTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-mdpi")
class TestScreenScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun snap(
        name: String,
        state: TestUiState,
        dark: Boolean,
    ) {
        compose.setContent {
            LearnmateTheme(darkTheme = dark, compact = false) {
                TestScreen(state, dark, 29, {}, {}, {}, {}, {}, {})
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/gradedtest/$name.png")
    }

    @Test fun s06MainLight() = snap("s06_main_light", testMainSample(), dark = false)

    @Test fun s06MainDark() = snap("s06_main_dark", testMainSample(), dark = true)

    @Test fun s06FeedbackLight() = snap("s06_feedback_light", testFeedbackSample, dark = false)

    @Test fun s06FeedbackDark() = snap("s06_feedback_dark", testFeedbackSample, dark = true)
}
