package app.learnmate.ui.settings

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasStateDescription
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

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h2400dp-mdpi")
class SubjectsSectionTest {
    @get:Rule val compose = createComposeRule()

    private fun show(
        subjects: SubjectsUiState = sampleSubjects(),
        actions: SubjectActions = SubjectActions(),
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
                actions,
                SAMPLE_NOW,
            )
        }
    }

    @Test
    fun rowsExposeExpandedState() {
        show()
        compose
            .onNodeWithTag("subject-row-1")
            .assert(hasStateDescription("Expanded"))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        compose
            .onNodeWithTag("subject-row-2")
            .assert(hasStateDescription("Collapsed"))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
    }

    @Test
    fun tapRowCallsToggle() {
        var toggled: Long? = null
        show(actions = SubjectActions(onToggle = { toggled = it }))
        compose.onNodeWithTag("subject-row-2").performScrollTo().performClick()
        assertEquals(2L, toggled)
    }

    @Test
    fun materialsShowNewestFirstWithDates() {
        show()
        compose.onNodeWithText("Added Sunday", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Linked 2 Nov", substring = true).assertIsDisplayed()
    }

    @Test
    fun materialDeleteOpensConfirmation() {
        var id: Long? = null
        show(actions = SubjectActions(onOpenDeleteMaterial = { id = it }))
        compose.onNodeWithTag("material-delete-22").performScrollTo().performClick()
        assertEquals(22L, id)
    }

    @Test
    fun addMaterialCallsHookWithSubjectId() {
        var id: Long? = null
        show(actions = SubjectActions(onAddMaterial = { id = it }))
        compose.onNodeWithText("+ Add material").performScrollTo().performClick()
        assertEquals(1L, id)
    }

    @Test
    fun emptySubjectShowsNoMaterial() {
        show(sampleSubjects(open = 5))
        compose.onNodeWithText(NO_MATERIAL).assertIsDisplayed()
        compose.onNodeWithText("+ Add material").assertIsDisplayed()
    }

    @Test
    fun noSubjectsShowsCopyAndAddButton() {
        var added = false
        show(SubjectsUiState(loading = false), SubjectActions(onOpenAdd = { added = true }))
        compose.onNodeWithText(NO_SUBJECTS).assertIsDisplayed()
        compose.onNodeWithText("+ Add subject").performClick()
        assertEquals(true, added)
    }

    @Test
    fun dialogShowsServerError() {
        show(sampleSubjects(dialog = SubjectDialog.Add("Science", error = "A subject with this name already exists")))
        compose.onNodeWithText("A subject with this name already exists").assertIsDisplayed()
    }

    @Test
    fun deleteSubjectDialogExplainsWhatGoes() {
        show(sampleSubjects(dialog = SubjectDialog.DeleteSubject(1, "Science")))
        compose.onNodeWithText(DELETE_SUBJECT_BODY).assertIsDisplayed()
    }
}
