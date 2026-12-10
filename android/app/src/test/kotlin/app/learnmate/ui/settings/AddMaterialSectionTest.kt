package app.learnmate.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.learnmate.data.settings.Appearance
import app.learnmate.ui.material.CLASSROOM_BLOCKED
import app.learnmate.ui.material.S02Alert
import app.learnmate.ui.theme.LearnmateTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h1200dp-mdpi")
class AddMaterialSectionTest {
    @get:Rule val compose = createComposeRule()

    private fun show(
        state: AddMaterialUiState = sampleAddMaterial().copy(uploads = emptyList()),
        actions: AddMaterialActions = AddMaterialActions(),
    ) = compose.setContent { LearnmateTheme { Column { AddMaterialDialogBody(state, actions) } } }

    @Test
    fun saveIsDisabledWithoutASubject() {
        show(sampleAddMaterial().copy(subjectId = null, uploads = emptyList()))
        compose.onNodeWithTag("material-save").assertIsNotEnabled()
        compose.onNodeWithTag("material-upload").assertIsDisplayed()
    }

    @Test
    fun saveIsEnabledWithASubject() {
        show()
        compose.onNodeWithTag("material-save").assertIsEnabled()
        compose.onNodeWithText("Add to Science").assertIsDisplayed()
    }

    @Test
    fun pickingNewSubjectCallsOnNewSubject() {
        var called = 0
        show(actions = AddMaterialActions(onNewSubject = { called++ }))
        compose.onNodeWithTag("material-subject").performClick()
        compose.onNodeWithTag("material-subject-new").performClick()
        assertEquals(1, called)
    }

    @Test
    fun pickingAnotherSubjectCallsOnSubject() {
        var picked = 0L
        show(actions = AddMaterialActions(onSubject = { picked = it }))
        compose.onNodeWithTag("material-subject").performClick()
        compose.onNodeWithTag("material-subject-2").performClick()
        assertEquals(2L, picked)
    }

    @Test
    fun uploadAreaCallsOnChooseFiles() {
        var called = 0
        show(actions = AddMaterialActions(onChooseFiles = { called++ }))
        compose.onNodeWithTag("material-upload").performClick()
        assertEquals(1, called)
    }

    @Test
    fun saveCallsOnSave() {
        var called = 0
        show(actions = AddMaterialActions(onSave = { called++ }))
        compose.onNodeWithTag("material-save").performClick()
        assertEquals(1, called)
    }

    @Test
    fun newSubjectFormShowsNameAndAddButton() {
        show(sampleAddMaterial().copy(subjectId = null, newSubject = NewSubjectForm(name = "Art", previousSubjectId = 1)))
        compose.onNodeWithTag("new-subject-name").assertIsDisplayed()
        compose.onNodeWithText("Add subject").assertIsEnabled()
    }

    @Test
    fun readingRowShowsProgress() {
        show(sampleAddMaterial())
        compose.onNodeWithText("Science chapter 5: Light.pdf").assertIsDisplayed()
        compose.onNodeWithText("Reading... 3 of 8 pages").assertIsDisplayed()
    }

    @Test
    fun errorsRender() {
        show(
            sampleAddMaterial().copy(
                classroomError = "Google refused access.",
                classroomBlocked = true,
                alert = S02Alert.Budget("Monthly AI budget reached"),
            ),
        )
        compose.onNodeWithTag("material-classroom-error").assertIsDisplayed()
        compose.onNodeWithTag("material-classroom-blocked").assertIsDisplayed()
        compose.onNodeWithTag("material-alert").assertIsDisplayed()
        compose.onNodeWithText("AI budget reached").assertIsDisplayed()
    }

    @Test
    fun closeButtonCallsOnDismiss() {
        var called = 0
        compose.setContent {
            LearnmateTheme {
                SettingsScreen(
                    sampleState(),
                    Appearance.MatchDevice,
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
                    subjects = sampleSubjects(),
                    addMaterial = sampleAddMaterial(),
                    addMaterialActions = AddMaterialActions(onDismiss = { called++ }),
                )
            }
        }
        compose.onNodeWithTag("dialog-close").performClick()
        assertEquals(1, called)
    }

    @Test
    fun blockedKeepsTheUploadFallback() {
        var called = 0
        show(
            sampleAddMaterial().copy(link = "https://classroom.google.com/c/NjQ1MjE", classroomBlocked = true),
            AddMaterialActions(onChooseFiles = { called++ }),
        )
        compose.onNodeWithTag("material-classroom-blocked").assertTextContains(CLASSROOM_BLOCKED)
        compose.onNodeWithTag("material-upload").assertIsDisplayed().performClick()
        assertEquals(1, called)
    }
}
