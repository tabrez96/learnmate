package app.learnmate.ui.material

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import app.learnmate.domain.PHOTO_FIX
import app.learnmate.ui.theme.LearnmateTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h800dp-mdpi")
class TodaysMaterialScreenTest {
    @get:Rule val compose = createComposeRule()

    private val toggled = mutableListOf<Long>()
    private val selected = mutableListOf<Long>()
    private var continues = 0
    private var newSubjects = 0
    private var chooseFiles = 0
    private val modes = mutableListOf<S02Mode>()

    private fun show(state: TodaysMaterialUiState) {
        compose.setContent {
            LearnmateTheme {
                TodaysMaterialScreen(
                    state,
                    false,
                    NOW,
                    {},
                    {},
                    { selected += it },
                    { toggled += it },
                    {},
                    {},
                    { chooseFiles++ },
                    { newSubjects++ },
                    {},
                    {},
                    {},
                    { continues++ },
                    {},
                    { modes += it },
                    {},
                    {},
                    {},
                )
            }
        }
    }

    @Test
    fun `continue is disabled until a ready material is ticked`() {
        show(loadedState(checked = emptySet()))
        compose.onNodeWithTag("continue").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun `continue is enabled with a ticked ready material and calls back`() {
        show(loadedState())
        compose
            .onNodeWithTag("continue")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        assertEquals(1, continues)
    }

    @Test
    fun `tapping a material row calls onToggleMaterial with its id`() {
        show(loadedState(checked = emptySet()))
        compose.onNodeWithText("Worksheet: Cells and tissues").performScrollTo().performClick()
        assertEquals(listOf(12L), toggled)
    }

    @Test
    fun `rows show meta and the last result or New`() {
        show(loadedState())
        compose.onNodeWithText("Added Sunday · 6 pages").assertExists()
        compose.onNodeWithText("Added 28 Oct · 3 photos").assertExists()
        compose.onNodeWithText("Linked 2 Nov").assertExists()
        compose.onNodeWithText("New").assertExists()
        compose.onNodeWithText("92% A").assertExists()
        compose.onNodeWithText("1 selected").assertExists()
    }

    @Test
    fun `tapping a subject and the new subject tile call back`() {
        show(loadedState())
        compose.onNodeWithText("Maths").performClick()
        compose.onNodeWithText("+ New subject").performClick()
        assertEquals(listOf(2L), selected)
        assertEquals(1, newSubjects)
    }

    @Test
    fun `empty subject shows the add-some text`() {
        show(loadedState(materials = emptyList(), checked = emptySet()))
        compose.onNodeWithText("No Science material yet. Add some on the right.").assertExists()
        compose.onNodeWithText("Add new Science material").assertExists()
    }

    @Test
    fun `no subjects hides the material columns and the recap link`() {
        show(TodaysMaterialUiState(loading = false, childName = "Omar"))
        compose.onNodeWithText("+ New subject").assertExists()
        compose.onAllNodesWithText("Add new", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("recap", substring = true).assertCountEquals(0)
        compose.onNodeWithTag("continue").assertIsNotEnabled()
    }

    @Test
    fun `budget alert shows the server message`() {
        show(loadedState().copy(alert = S02Alert.Budget("Monthly AI budget reached")))
        compose.onNodeWithTag("s02-alert").performScrollTo().assertExists()
        compose.onNodeWithText("AI budget reached").assertExists()
        compose.onNode(hasText("Monthly AI budget reached")).assertExists()
    }

    @Test
    fun `fallback title without a child name`() {
        show(loadedState().copy(childName = null))
        compose.onNodeWithText("What should we learn today?").assertExists()
    }

    @Test
    fun `reading and failed material show their chips`() {
        val base = sampleMaterials()
        show(loadedState(listOf(base[0].copy(status = "reading"), base[1].copy(status = "failed")), emptySet()))
        compose.onNodeWithText("Reading...").assertExists()
        compose.onNodeWithText("Couldn't read").assertExists()
    }

    @Test
    fun `tapping the upload area offers photo and files`() {
        show(loadedState())
        compose.onNodeWithTag("upload-area").performClick()
        compose.onNodeWithText("Take a photo").assertExists()
        compose.onNodeWithText("Choose files").performClick()
        assertEquals(1, chooseFiles)
    }

    @Test
    fun `reading row shows page progress`() {
        show(loadedState().copy(uploads = listOf(readingUpload())))
        compose.onNodeWithText("Reading... 2 of 4 pages").assertExists()
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(0.5f, 0f..1f))).assertExists()
    }

    @Test
    fun `failed photo row shows the fix`() {
        show(loadedState().copy(uploads = listOf(failedUpload())))
        compose.onNodeWithText("Couldn't read").assertExists()
        compose.onNodeWithText(PHOTO_FIX).assertExists()
    }

    @Test
    fun `recap link opens recap`() {
        show(loadedState())
        compose.onNodeWithTag("recap-link").performScrollTo().performClick()
        assertEquals(listOf(S02Mode.Recap), modes)
    }

    @Test
    fun `test only segment switches mode`() {
        show(loadedState())
        compose.onNodeWithText("Test only").performClick()
        assertEquals(listOf(S02Mode.TestOnly), modes)
    }

    @Test
    fun `empty test only links back to learn`() {
        show(mathsState(S02Mode.TestOnly).copy(materials = emptyList()))
        compose.onNodeWithText("Nothing to test in Maths yet").assertExists()
        compose.onNodeWithTag("back-to-learn").performClick()
        assertEquals(listOf(S02Mode.Learn), modes)
    }

    @Test
    fun `recap shows the suggestion and the picked chapter`() {
        show(mathsState(S02Mode.Recap).copy(recapChapterId = 201))
        compose.onNodeWithTag("recap-suggestion").assertExists()
        compose.onNodeWithTag("continue").assertIsEnabled()
    }

    private fun showClassroom(
        state: TodaysMaterialUiState,
        onChange: (String) -> Unit = {},
        onAdd: () -> Unit = {},
    ) {
        compose.setContent {
            LearnmateTheme {
                TodaysMaterialScreen(
                    state,
                    false,
                    NOW,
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
                    {},
                    {},
                    {},
                    {},
                    {},
                    {},
                    onClassroomLinkChange = onChange,
                    onAddClassroomLink = onAdd,
                )
            }
        }
    }

    @Test
    fun `typing a classroom link reports each change`() {
        val typed = mutableListOf<String>()
        showClassroom(loadedState(), onChange = { typed += it })
        compose.onNodeWithTag("classroom-link").performScrollTo().performTextInput("abc")
        assertEquals(listOf("abc"), typed)
    }

    @Test
    fun `Add and the Go key add the link`() {
        var adds = 0
        showClassroom(loadedState().copy(classroomLink = "https://classroom.google.com/c/x"), onAdd = { adds++ })
        compose.onNodeWithTag("classroom-add").performScrollTo().performClick()
        compose.onNodeWithTag("classroom-link").performImeAction()
        assertEquals(2, adds)
    }

    @Test
    fun `classroom error shows the server message`() {
        showClassroom(loadedState().copy(classroomLink = "x", classroomError = "Link is not a Classroom post."))
        compose.onNodeWithTag("classroom-error").performScrollTo().assertTextContains("Link is not a Classroom post.")
    }

    @Test
    fun `blocked state shows the upload fallback and hides Add`() {
        showClassroom(loadedState().copy(classroomLink = "x", classroomBlocked = true))
        compose.onNodeWithTag("classroom-blocked").performScrollTo().assertTextContains(CLASSROOM_BLOCKED)
        compose.onAllNodesWithTag("classroom-add").assertCountEquals(0)
        compose.onNodeWithTag("upload-area").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("upload-area").performClick()
        compose.onNodeWithTag("choose-files").assertIsDisplayed()
        compose.onNodeWithTag("take-photo").assertIsDisplayed()
    }

    @Test
    fun `busy link shows Adding and no Add button`() {
        showClassroom(loadedState().copy(classroomLink = "x", classroomBusy = true))
        compose.onNodeWithText("Adding...").performScrollTo().assertExists()
        compose.onAllNodesWithTag("classroom-add").assertCountEquals(0)
    }

    @Test
    fun `classroom reading row shows CLS and the material title`() {
        val row =
            readingUpload().copy(
                fileName = CLASSROOM_ROW_NAME,
                classroom = true,
                material = readingUpload().material!!.copy(kind = "classroom", title = "Photosynthesis worksheet"),
            )
        showClassroom(loadedState().copy(uploads = listOf(row)))
        compose.onAllNodesWithText("CLS").assertCountEquals(2) // the library row and the new Classroom row
        compose.onNodeWithText("Photosynthesis worksheet").assertExists()
        compose.onNodeWithText("Reading...").assertExists()
    }
}
