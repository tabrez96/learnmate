package app.learnmate.ui.result

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.learnmate.session.result.TestResultUiState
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
class TestResultScreenScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun snap(
        name: String,
        state: TestResultUiState,
        dark: Boolean,
    ) {
        compose.setContent {
            LearnmateTheme(darkTheme = dark, compact = false) {
                TestResultScreen(state, dark, 34, true, {}, {}, {}, {})
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/result/$name.png")
    }

    @Test fun s07MainLight() = snap("s07_main_light", resultMainSample(), dark = false)

    @Test fun s07MainDark() = snap("s07_main_dark", resultMainSample(), dark = true)

    @Test fun s07TelegramOfflineLight() = snap("s07_telegram_offline_light", resultMainSample(delivery = "retrying"), dark = false)

    @Test fun s07PerfectScoreLight() = snap("s07_perfect_score_light", resultMainSample(wrongCount = 0, newBadge = null), dark = false)
}
