package app.learnmate.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.learnmate.data.settings.Appearance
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
@Config(qualifiers = "w1280dp-h1200dp-mdpi")
class SettingsScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun snap(
        name: String,
        state: SettingsUiState = sampleState(),
        dark: Boolean = false,
        subjects: SubjectsUiState = sampleSubjects(),
        exams: ExamsUiState = sampleExams(),
        addMaterial: AddMaterialUiState = AddMaterialUiState(),
    ) {
        compose.setContent { Screen(state, dark, subjects, exams, addMaterial) }
        compose.onRoot().captureRoboImage("src/test/screenshots/settings/$name.png")
    }

    @Composable
    private fun Screen(
        state: SettingsUiState,
        dark: Boolean,
        subjects: SubjectsUiState,
        exams: ExamsUiState,
        addMaterial: AddMaterialUiState,
    ) = LearnmateTheme(darkTheme = dark) {
        SettingsScreen(
            state,
            if (dark) Appearance.Dark else Appearance.Light,
            dark,
            {},
            {},
            {},
            {},
            {},
            {},
            {},
            {},
            {},
            SettingsDialogActions(),
            subjects,
            SubjectActions(),
            SAMPLE_NOW,
            exams,
            ExamActions(),
            addMaterial,
        )
    }

    @Test
    fun settingsLight() = snap("settingsLight")

    @Test
    fun settingsDark() = snap("settingsDark", dark = true)

    @Test
    fun settingsNotConnectedLight() = snap("settingsNotConnectedLight", sampleState(sampleFamily(telegram = false)))

    @Test
    fun settingsChangePasswordLight() =
        snap("settingsChangePasswordLight", sampleState(dialog = SettingsDialog.ChangePassword(current = "x")))

    @Test
    fun settingsDeleteDialogLight() = snap("settingsDeleteDialogLight", sampleState(dialog = SettingsDialog.DeleteData()))

    @Test
    fun settingsNoSubjectsLight() = snap("settingsNoSubjectsLight", subjects = SubjectsUiState(loading = false))

    @Test
    fun settingsEmptySubjectLight() = snap("settingsEmptySubjectLight", subjects = sampleSubjects(open = 5))

    @Test
    fun settingsDeleteSubjectDialogLight() =
        snap("settingsDeleteSubjectDialogLight", subjects = sampleSubjects(dialog = SubjectDialog.DeleteSubject(1, "Science")))

    @Test
    fun settingsNoExamsLight() = snap("settingsNoExamsLight", exams = sampleExams(emptyList()))

    @Test
    fun settingsAddExamDialogLight() = snap("settingsAddExamDialogLight", exams = sampleExams(dialog = addDialog()))

    @Test
    fun settingsAddExamDialogDark() = snap("settingsAddExamDialogDark", dark = true, exams = sampleExams(dialog = addDialog()))

    @Test
    fun settingsRemoveExamDialogLight() {
        val back = ExamDialog.Edit(1, 1, "half-yearly", LocalDate.of(2026, 11, 23))
        snap("settingsRemoveExamDialogLight", exams = sampleExams(dialog = ExamDialog.ConfirmRemove(1, "Science half-yearly", back)))
    }

    private fun addDialog() = ExamDialog.Edit(subjectId = 1, name = "half-yearly", date = LocalDate.of(2026, 11, 23))

    @Test
    fun settingsAddMaterialLight() = snap("settingsAddMaterialLight", addMaterial = sampleAddMaterial())

    @Test
    fun settingsAddMaterialDark() = snap("settingsAddMaterialDark", dark = true, addMaterial = sampleAddMaterial())

    private fun blockedMaterial() = sampleAddMaterial().copy(link = "https://classroom.google.com/c/NjQ1MjE", classroomBlocked = true)

    @Test
    fun settingsAddMaterialClassroomBlockedLight() = snap("settingsAddMaterialClassroomBlockedLight", addMaterial = blockedMaterial())

    @Test
    fun settingsAddMaterialClassroomBlockedDark() =
        snap("settingsAddMaterialClassroomBlockedDark", dark = true, addMaterial = blockedMaterial())

    @Test
    @Config(qualifiers = "w400dp-h2400dp-mdpi")
    fun settingsPhoneLight() = snap("settingsPhoneLight")
}
