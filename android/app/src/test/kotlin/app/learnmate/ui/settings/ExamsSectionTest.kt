package app.learnmate.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.learnmate.data.settings.Appearance
import app.learnmate.ui.theme.LearnmateTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h2400dp-mdpi")
class ExamsSectionTest {
    @get:Rule val compose = createComposeRule()

    private fun show(
        exams: ExamsUiState = sampleExams(),
        actions: ExamActions = ExamActions(),
        subjects: SubjectsUiState = sampleSubjects(),
    ) = compose.setContent {
        LearnmateTheme {
            SettingsScreen(
                sampleState(),
                Appearance.Light,
                false,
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
                actions,
            )
        }
    }

    private val editDialog = ExamDialog.Edit(examId = 1, subjectId = 1, name = "half-yearly", date = LocalDate.of(2026, 11, 23))

    @Test
    fun emptyStateShowsTheCopy() {
        show(sampleExams(emptyList()))
        compose.onNodeWithText(NO_EXAMS).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun rowsShowTitleAndDateSortedByDate() {
        show()
        compose.onNodeWithText("Science half-yearly").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Monday 23 November").assertIsDisplayed()
        compose.onNodeWithText("Maths unit test").assertIsDisplayed()
        compose.onNodeWithText("Friday 4 December").assertIsDisplayed()
    }

    @Test
    fun editButtonOpensThatExam() {
        var opened = -1L
        show(actions = ExamActions(onOpenEdit = { opened = it }))
        compose.onNodeWithTag("exam-row-1").performScrollTo()
        compose.onNode(hasText("Edit") and hasAnyAncestor(hasTestTag("exam-row-1"))).performClick()
        assertEquals(1L, opened)
    }

    @Test
    fun addExamIsDisabledWithoutSubjects() {
        show(subjects = SubjectsUiState(loading = false))
        compose.onNodeWithText("+ Add exam").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun addExamOpensTheDialog() {
        var added = false
        show(actions = ExamActions(onOpenAdd = { added = true }))
        compose
            .onNodeWithText("+ Add exam")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        assertEquals(true, added)
    }

    @Test
    fun saveIsDisabledUntilSubjectAndDateAreSet() {
        show(sampleExams(dialog = ExamDialog.Edit()))
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithTag("exam-subject").assertIsDisplayed()
        compose.onNodeWithTag("exam-date").assertIsDisplayed()
    }

    @Test
    fun saveIsEnabledWhenComplete() {
        show(sampleExams(dialog = editDialog))
        compose.onNodeWithText("Save").assertIsEnabled()
    }

    @Test
    fun pickingASubjectReportsIt() {
        var picked = -1L
        show(sampleExams(dialog = ExamDialog.Edit()), ExamActions(onSubject = { picked = it }))
        compose.onNodeWithTag("exam-subject").performClick()
        compose.onNodeWithTag("exam-subject-2").performClick()
        assertEquals(2L, picked)
    }

    @Test
    fun removeInTheEditDialogOnlyOpensTheConfirmation() {
        var openRemove = 0
        var submitted = 0
        show(sampleExams(dialog = editDialog), ExamActions(onOpenRemove = { openRemove++ }, onSubmit = { submitted++ }))
        compose.onNodeWithText("Remove exam").performClick()
        assertEquals(1, openRemove)
        assertEquals(0, submitted)
    }

    @Test
    fun theConfirmationsRemoveButtonSubmits() {
        var submitted = 0
        var cancelled = 0
        val confirm = ExamDialog.ConfirmRemove(1, "Science half-yearly", editDialog)
        show(sampleExams(dialog = confirm), ExamActions(onSubmit = { submitted++ }, onCancelRemove = { cancelled++ }))
        compose.onNodeWithText(REMOVE_EXAM_BODY).assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Remove exam").performClick()
        assertEquals(1, cancelled)
        assertEquals(1, submitted)
    }
}
