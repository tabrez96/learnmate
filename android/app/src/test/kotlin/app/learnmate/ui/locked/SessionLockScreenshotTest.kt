package app.learnmate.ui.locked

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.learnmate.domain.PinPadState
import app.learnmate.session.InactivityPhase
import app.learnmate.session.locked.UnlockUiState
import app.learnmate.session.locked.warningTitle
import app.learnmate.ui.theme.LearnmateTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-mdpi")
class SessionLockScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val now = Instant.parse("2026-01-01T19:12:00Z")

    private fun locked(
        name: String,
        state: UnlockUiState,
        dark: Boolean,
    ) {
        compose.setContent {
            LearnmateTheme(darkTheme = dark, compact = false) {
                SessionLockedScreen(
                    state,
                    "Omar",
                    "19:12",
                    "Lesson with your mentor · step 4 of 6",
                    31,
                    dark,
                    now,
                    {},
                    {},
                    {},
                    {},
                    {},
                    {},
                )
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/locked/$name.png")
    }

    private fun warning(
        name: String,
        dark: Boolean,
    ) {
        compose.setContent {
            LearnmateTheme(darkTheme = dark, compact = false) {
                SessionLockHost(
                    phase = InactivityPhase.Warning,
                    warning = { InactivityWarning(45, reduceMotion = true) {} },
                    warningTitle = warningTitle("Omar"),
                    onKeepGoing = {},
                    locked = {},
                    content = { Box(Modifier.fillMaxSize()) { Text("Hi Omar! Ready to learn?") } },
                )
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/locked/$name.png")
    }

    private val wrong = UnlockUiState(pad = PinPadState().wrong(now).wrong(now).wrong(now))
    private val padLocked = UnlockUiState(pad = (1..5).fold(PinPadState()) { pad, _ -> pad.wrong(now) }.copy(showWrong = false))

    @Test fun lockedLight() = locked("locked_light", UnlockUiState(), dark = false)

    @Test fun lockedDark() = locked("locked_dark", UnlockUiState(), dark = true)

    @Test fun warningLight() = warning("warning_light", dark = false)

    @Test fun warningDark() = warning("warning_dark", dark = true)

    @Test fun wrongPinLight() = locked("wrong_pin_light", wrong, dark = false)

    @Test fun wrongPinDark() = locked("wrong_pin_dark", wrong, dark = true)

    @Test fun padLockedLight() = locked("pad_locked_light", padLocked, dark = false)

    @Test fun padLockedDark() = locked("pad_locked_dark", padLocked, dark = true)
}
