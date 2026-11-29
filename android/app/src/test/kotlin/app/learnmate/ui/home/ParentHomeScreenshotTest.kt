package app.learnmate.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.learnmate.data.api.TodayDto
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
class ParentHomeScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val state = ParentHomeUiState(loading = false, home = sampleHome())

    private fun snap(
        name: String,
        dark: Boolean = false,
        compact: Boolean = false,
        s: ParentHomeUiState = state,
    ) {
        compose.setContent { Screen(s, dark, compact) }
        compose.onRoot().captureRoboImage("src/test/screenshots/home/$name.png")
    }

    @Composable
    private fun Screen(
        s: ParentHomeUiState,
        dark: Boolean,
        compact: Boolean,
    ) = LearnmateTheme(darkTheme = dark, compact = compact) {
        ParentHomeScreen(s, dark, NOW, {}, {}, {}, {}, {})
    }

    @Test
    fun homeLight() = snap("homeLight")

    @Test
    fun homeDark() = snap("homeDark", dark = true)

    @Test
    @Config(qualifiers = "w400dp-h1900dp-mdpi")
    fun homePhoneLight() = snap("homePhoneLight", compact = true)

    @Test
    fun homeDoneLight() = snap("homeDoneLight", s = state.copy(home = sampleHome(TodayDto("done", 80, "B"))))

    @Test
    fun homeLoadingLight() = snap("homeLoadingLight", s = ParentHomeUiState())

    @Test
    fun homeErrorLight() = snap("homeErrorLight", s = state.copy(allFailed = true))
}
