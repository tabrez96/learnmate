package app.learnmate.ui.handover

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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
class HandOverScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun snap(
        name: String,
        state: HandOverUiState = sampleHandOver(),
        dark: Boolean = false,
    ) {
        compose.setContent {
            LearnmateTheme(darkTheme = dark) { HandOverScreen(state, dark, {}, {}, {}, {}, {}, {}, {}) }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/handover/$name.png")
    }

    @Test
    fun mainLight() = snap("mainLight")

    @Test
    fun mainDark() = snap("mainDark", dark = true)

    @Test
    fun hiddenLight() = snap("hiddenLight", sampleHandOver().copy(hidden = true))

    @Test
    fun newPinConfirmLight() = snap("newPinConfirmLight", sampleHandOver().copy(confirmOpen = true))

    @Test
    fun newPinLight() = snap("newPinLight", sampleHandOver().copy(pin = "9153", newPinMade = true))

    @Test
    fun testOnlyLight() = snap("testOnlyLight", sampleHandOver().copy(type = "test_only", questionCount = 10))

    @Test
    fun telegramWarningLight() = snap("telegramWarningLight", sampleHandOver().copy(telegramConnected = false))
}
