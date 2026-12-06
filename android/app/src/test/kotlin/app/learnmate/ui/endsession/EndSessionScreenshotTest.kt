package app.learnmate.ui.endsession

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.learnmate.session.end.EndSessionUiState
import app.learnmate.ui.theme.LearnmateTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-mdpi")
class EndSessionScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun snap(
        name: String,
        state: EndSessionUiState,
        dark: Boolean,
    ) {
        compose.setContent {
            LearnmateTheme(darkTheme = dark, compact = false) {
                EndSessionScreen(
                    state,
                    dark,
                    36,
                    sampleNow,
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
                    {},
                    zone = ZoneOffset.UTC,
                )
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/endsession/$name.png")
    }

    @Test fun mainLight() = snap("main_light", mainSample, dark = false)

    @Test fun mainDark() = snap("main_dark", mainSample, dark = true)

    @Test fun wrongPinLight() = snap("wrong_pin_light", wrongPinSample, dark = false)

    @Test fun wrongPinDark() = snap("wrong_pin_dark", wrongPinSample, dark = true)

    @Test fun lockedLight() = snap("locked_light", lockedSample, dark = false)

    @Test fun lockedDark() = snap("locked_dark", lockedSample, dark = true)

    @Test fun pinSentLight() = snap("pin_sent_light", pinSentSample, dark = false)

    @Test fun pinSentDark() = snap("pin_sent_dark", pinSentSample, dark = true)

    @Test fun fallbackLight() = snap("fallback_light", fallbackSample, dark = false)

    @Test fun fallbackDark() = snap("fallback_dark", fallbackSample, dark = true)

    @Test fun fallbackWrongLight() = snap("fallback_wrong_light", fallbackWrongSample, dark = false)

    @Test fun fallbackWrongDark() = snap("fallback_wrong_dark", fallbackWrongSample, dark = true)

    @Test fun endedLight() = snap("ended_light", endedSample, dark = false)

    @Test fun endedDark() = snap("ended_dark", endedSample, dark = true)

    @Test fun endedWithLocksLight() = snap("ended_locks_light", endedWithLocksSample, dark = false)

    @Test fun endedWithLocksDark() = snap("ended_locks_dark", endedWithLocksSample, dark = true)

    @Test fun endedOfflineLight() = snap("ended_offline_light", endedOfflineSample, dark = false)

    @Test fun endedOfflineDark() = snap("ended_offline_dark", endedOfflineSample, dark = true)

    @Test fun missedNoteLight() = snap("missed_note_light", missedNoteSample, dark = false)

    @Test fun missedNoteDark() = snap("missed_note_dark", missedNoteSample, dark = true)
}
