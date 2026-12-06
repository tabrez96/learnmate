package app.learnmate.ui.sessionhome

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.learnmate.session.home.SessionHomeUiState
import app.learnmate.ui.theme.LearnmateTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-mdpi")
class SessionHomeScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun snap(
        name: String,
        state: SessionHomeUiState,
        dark: Boolean,
        minutes: Int = 24,
    ) {
        compose.setContent {
            LearnmateTheme(darkTheme = dark, compact = false) {
                SessionHomeScreen(
                    state,
                    dark,
                    minutes,
                    LocalDate.of(2026, 12, 7),
                    {},
                    {},
                    {},
                    {},
                    {},
                    {},
                    {},
                    {},
                    {},
                    {},
                )
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/sessionhome/$name.png")
    }

    @Test fun mainLight() = snap("main_light", mainSample, dark = false)

    @Test fun mainDark() = snap("main_dark", mainSample, dark = true)

    @Test fun surpriseLight() = snap("surprise_light", surpriseSample, dark = false, minutes = 31)

    @Test fun surpriseDark() = snap("surprise_dark", surpriseSample, dark = true, minutes = 31)

    @Test fun testOnlyLight() = snap("test_only_light", testOnlySample, dark = false)

    @Test fun testOnlyDark() = snap("test_only_dark", testOnlySample, dark = true)

    @Test fun weeklyLight() = snap("weekly_light", weeklySample, dark = false)

    @Test fun recapLight() = snap("recap_light", recapSample, dark = false)

    @Test fun warmupQuizLight() = snap("warmup_quiz_light", quizSample, dark = false)
}
