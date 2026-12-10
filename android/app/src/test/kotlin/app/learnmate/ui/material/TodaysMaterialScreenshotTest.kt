package app.learnmate.ui.material

import androidx.compose.runtime.Composable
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
class TodaysMaterialScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private fun snap(
        name: String,
        state: TodaysMaterialUiState,
        dark: Boolean = false,
    ) {
        compose.setContent { Screen(state, dark) }
        compose.onRoot().captureRoboImage("src/test/screenshots/material/$name.png")
    }

    @Composable
    private fun Screen(
        s: TodaysMaterialUiState,
        dark: Boolean,
    ) = LearnmateTheme(darkTheme = dark) {
        TodaysMaterialScreen(s, dark, NOW, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
    }

    private val main = loadedState()
    private val empty = loadedState(materials = emptyList(), checked = emptySet())
    private val failedState = loadedState(checked = emptySet()).copy(uploads = listOf(failedUpload()))
    private val none = TodaysMaterialUiState(loading = false, childName = "Omar")
    private val budget = main.copy(alert = S02Alert.Budget("Monthly AI budget reached. New lessons start again next month."))

    @Test
    fun mainLight() = snap("mainLight", main)

    @Test
    fun mainDark() = snap("mainDark", main, dark = true)

    @Test
    fun emptySubjectLight() = snap("emptySubjectLight", empty)

    @Test
    fun emptySubjectDark() = snap("emptySubjectDark", empty, dark = true)

    @Test
    fun noSubjectsLight() = snap("noSubjectsLight", none)

    @Test
    fun noSubjectsDark() = snap("noSubjectsDark", none, dark = true)

    // Taller, so the alert under the columns is inside the picture.
    @Test
    @Config(qualifiers = "w1280dp-h1000dp-mdpi")
    fun budgetAlertLight() = snap("budgetAlertLight", budget)

    @Test
    @Config(qualifiers = "w1280dp-h1000dp-mdpi")
    fun budgetAlertDark() = snap("budgetAlertDark", budget, dark = true)

    @Test
    fun uploadReadingLight() = snap("uploadReadingLight", main.copy(uploads = listOf(readingUpload())))

    @Test
    fun uploadReadingDark() = snap("uploadReadingDark", main.copy(uploads = listOf(readingUpload())), dark = true)

    @Test
    @Config(qualifiers = "w1280dp-h1000dp-mdpi")
    fun uploadFailedLight() = snap("uploadFailedLight", failedState)

    @Test
    @Config(qualifiers = "w1280dp-h1000dp-mdpi")
    fun uploadFailedDark() = snap("uploadFailedDark", failedState, dark = true)

    private val classroomBlocked = failedState.copy(classroomLink = "https://classroom.google.com/c/NjQ1MjE", classroomBlocked = true)

    @Test
    @Config(qualifiers = "w1280dp-h1000dp-mdpi")
    fun classroomBlockedLight() = snap("classroomBlockedLight", classroomBlocked)

    @Test
    @Config(qualifiers = "w1280dp-h1000dp-mdpi")
    fun classroomBlockedDark() = snap("classroomBlockedDark", classroomBlocked, dark = true)

    private val classroomInvalid =
        failedState.copy(
            classroomLink = "https://classroom.google.com/c/NjQ1MjE",
            classroomError =
                "This isn't a Google Classroom assignment or material link. " +
                    "Open the post in Classroom, copy its link and paste it here.",
        )

    @Test
    @Config(qualifiers = "w1280dp-h1000dp-mdpi")
    fun classroomInvalidLight() = snap("classroomInvalidLight", classroomInvalid)

    @Test
    @Config(qualifiers = "w1280dp-h1000dp-mdpi")
    fun classroomInvalidDark() = snap("classroomInvalidDark", classroomInvalid, dark = true)

    private val classroomReading =
        main.copy(
            uploads =
                listOf(
                    readingUpload().copy(
                        fileName = CLASSROOM_ROW_NAME,
                        classroom = true,
                        material = readingUpload().material!!.copy(kind = "classroom", title = "Photosynthesis worksheet"),
                    ),
                ),
        )

    @Test
    fun classroomReadingLight() = snap("classroomReadingLight", classroomReading)

    @Test
    fun classroomReadingDark() = snap("classroomReadingDark", classroomReading, dark = true)

    @Test
    fun addSubjectDialogLight() = snap("addSubjectDialogLight", main.copy(addSubjectOpen = true, addSubjectName = "Art"))

    private val testOnly = mathsState(S02Mode.TestOnly).copy(testChapterIds = setOf(201L, 202L))
    private val recap = mathsState(S02Mode.Recap).copy(recapChapterId = 201)
    private val nothing = mathsState(S02Mode.TestOnly).copy(materials = emptyList())

    @Test
    fun testOnlyLight() = snap("testOnlyLight", testOnly)

    @Test
    fun testOnlyDark() = snap("testOnlyDark", testOnly, dark = true)

    @Test
    fun recapLight() = snap("recapLight", recap)

    @Test
    fun recapDark() = snap("recapDark", recap, dark = true)

    @Test
    fun nothingToTestLight() = snap("nothingToTestLight", nothing)

    @Test
    fun nothingToTestDark() = snap("nothingToTestDark", nothing, dark = true)
}
