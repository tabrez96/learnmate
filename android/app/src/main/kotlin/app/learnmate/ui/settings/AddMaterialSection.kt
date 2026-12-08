package app.learnmate.ui.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.learnmate.domain.couldntReadFix
import app.learnmate.ui.components.AlertTone
import app.learnmate.ui.components.GhostButton
import app.learnmate.ui.components.LearnmateAlert
import app.learnmate.ui.components.PrimaryButton
import app.learnmate.ui.components.learnmateFieldColors
import app.learnmate.ui.material.CLASSROOM_BLOCKED
import app.learnmate.ui.material.S02Alert
import app.learnmate.ui.material.UploadRowView
import app.learnmate.ui.material.failed
import app.learnmate.ui.theme.LearnmateShapes
import app.learnmate.ui.theme.LearnmateTheme

data class AddMaterialActions(
    val onSubject: (Long) -> Unit = {},
    val onNewSubject: () -> Unit = {},
    val onNewSubjectName: (String) -> Unit = {},
    val onSaveNewSubject: () -> Unit = {},
    val onCancelNewSubject: () -> Unit = {},
    val onChooseFiles: () -> Unit = {},
    val onLink: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

@Composable
fun ColumnScope.AddMaterialDialogBody(
    state: AddMaterialUiState,
    actions: AddMaterialActions,
) {
    val form = state.newSubject
    if (form != null) {
        NewSubjectBody(form, actions)
        return
    }
    val colors = LearnmateTheme.colors
    FieldLabel("Subject")
    PickerField(
        label = "Subject",
        value = state.subject?.name.orEmpty(),
        placeholder = PICK_SUBJECT,
        tag = "material-subject",
        enabled = state.canChangeSubject,
        showLabel = false,
        trailing = { Text("▾", color = colors.inkSoft) },
    ) { open, close ->
        DropdownMenu(expanded = open, onDismissRequest = close) {
            state.subjects.forEach { s ->
                DropdownMenuItem(
                    text = { Text(s.name) },
                    onClick = {
                        close()
                        actions.onSubject(s.id)
                    },
                    modifier = Modifier.testTag("material-subject-${s.id}"),
                )
            }
            DropdownMenuItem(
                text = { Text(NEW_SUBJECT) },
                onClick = {
                    close()
                    actions.onNewSubject()
                },
                modifier = Modifier.testTag("material-subject-new"),
            )
        }
    }
    val canPick = state.canPick
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 90.dp)
            .alpha(if (canPick) 1f else 0.5f)
            .clip(LearnmateShapes.tile)
            .clickable(enabled = canPick, role = Role.Button, onClickLabel = "Add files") { actions.onChooseFiles() }
            .testTag("material-upload")
            .border(1.5.dp, colors.blue.copy(alpha = 0.4f), LearnmateShapes.tile)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Take a photo or choose files",
            color = colors.ink,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        )
        Text(
            "Photos, PDF or Word. Several files are fine.",
            color = colors.inkSoft,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodySmall,
        )
    }
    state.uploads.forEach { row ->
        UploadRowView(row, state.subject?.name.orEmpty())
        if (row.failed) {
            val fix =
                row.rejected ?: couldntReadFix(
                    row.material
                        ?.fileTypes
                        .orEmpty()
                        .ifEmpty { listOf(row.mimeType) },
                    row.material?.error,
                )
            LearnmateAlert(fix, AlertTone.Error, Modifier.fillMaxWidth())
        }
    }
    FieldLabel("Or a Google Classroom link")
    OutlinedTextField(
        state.link,
        actions.onLink,
        Modifier.fillMaxWidth().testTag("material-link"),
        readOnly = state.saving,
        singleLine = true,
        isError = state.classroomError != null,
        placeholder = { Text("Paste a class or assignment link", color = colors.inkSoft) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        shape = LearnmateShapes.input,
        colors = learnmateFieldColors(),
    )
    state.classroomError?.let { LearnmateAlert(it, AlertTone.Error, Modifier.fillMaxWidth().testTag("material-classroom-error")) }
    if (state.classroomBlocked) {
        LearnmateAlert(CLASSROOM_BLOCKED, AlertTone.Warning, Modifier.fillMaxWidth().testTag("material-classroom-blocked"))
    }
    state.alert?.let {
        val modifier = Modifier.fillMaxWidth().testTag("material-alert")
        when (it) {
            is S02Alert.Budget -> LearnmateAlert(it.message, AlertTone.Warning, modifier, title = "AI budget reached")
            is S02Alert.Failed -> LearnmateAlert(it.message, AlertTone.Error, modifier)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(
            state.footer().orEmpty(),
            Modifier.weight(1f).padding(end = 12.dp),
            color = colors.inkSoft,
            style = MaterialTheme.typography.bodySmall,
        )
        PrimaryButton(
            if (state.saving) "Adding..." else state.saveLabel(),
            actions.onSave,
            Modifier.testTag("material-save"),
            enabled = state.canSave,
        )
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, color = LearnmateTheme.colors.ink, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
}

@Composable
private fun ColumnScope.NewSubjectBody(
    form: NewSubjectForm,
    actions: AddMaterialActions,
) {
    OutlinedTextField(
        form.name,
        actions.onNewSubjectName,
        Modifier.fillMaxWidth().testTag("new-subject-name"),
        label = { Text("Name") },
        singleLine = true,
        enabled = !form.busy,
        shape = LearnmateShapes.input,
        colors = learnmateFieldColors(),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { actions.onSaveNewSubject() }),
    )
    form.error?.let { LearnmateAlert(it, AlertTone.Error) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        GhostButton("Cancel", actions.onCancelNewSubject)
        PrimaryButton("Add subject", actions.onSaveNewSubject, enabled = validName(form.name) && !form.busy)
    }
}
