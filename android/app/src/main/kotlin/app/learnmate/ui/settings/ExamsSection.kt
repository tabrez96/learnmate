package app.learnmate.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import app.learnmate.data.api.SubjectDto
import app.learnmate.ui.components.AlertTone
import app.learnmate.ui.components.DangerButton
import app.learnmate.ui.components.GhostButton
import app.learnmate.ui.components.LearnmateAlert
import app.learnmate.ui.components.PrimaryButton
import app.learnmate.ui.components.learnmateFieldColors
import app.learnmate.ui.theme.LearnmateShapes
import app.learnmate.ui.theme.LearnmateTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

data class ExamActions(
    val onRetryLoad: () -> Unit = {},
    val onOpenAdd: () -> Unit = {},
    val onOpenEdit: (Long) -> Unit = {},
    val onSubject: (Long) -> Unit = {},
    val onName: (String) -> Unit = {},
    val onDate: (LocalDate) -> Unit = {},
    val onOpenRemove: () -> Unit = {},
    val onCancelRemove: () -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

@Composable
fun ColumnScope.ExamsBody(
    state: ExamsUiState,
    actions: ExamActions,
    today: LocalDate,
) {
    val colors = LearnmateTheme.colors
    Text(EXAMS_INTRO, color = colors.inkSoft, style = MaterialTheme.typography.bodySmall)
    val upcoming = upcomingExams(state.exams, today)
    when {
        state.loading -> Placeholder()
        state.loadFailed -> {
            LearnmateAlert(EXAMS_FAILED, AlertTone.Error)
            GhostButton("Try again", actions.onRetryLoad)
        }
        upcoming.isEmpty() -> Text(NO_EXAMS, color = colors.inkSoft, style = MaterialTheme.typography.bodyLarge)
        else ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                upcoming.forEach { exam ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .testTag("exam-row-${exam.id}")
                            .background(colors.card, LearnmateShapes.button)
                            .border(1.dp, colors.line, LearnmateShapes.button)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(examTitle(exam.subjectName, exam.name), color = colors.ink, style = MaterialTheme.typography.titleSmall)
                            Text(
                                examDateLine(LocalDate.parse(exam.date), today),
                                color = colors.inkSoft,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        GhostButton("Edit", { actions.onOpenEdit(exam.id) }, enabled = !state.busy)
                    }
                }
            }
    }
}

@Composable
fun ColumnScope.ExamDialogBody(
    d: ExamDialog,
    subjects: List<SubjectDto>,
    busy: Boolean,
    today: LocalDate,
    actions: ExamActions,
) {
    val colors = LearnmateTheme.colors
    when (d) {
        is ExamDialog.Edit -> {
            PickerField(
                label = "Subject",
                value = subjects.firstOrNull { it.id == d.subjectId }?.name.orEmpty(),
                placeholder = "Pick a subject",
                tag = "exam-subject",
                enabled = !busy,
            ) { open, close ->
                DropdownMenu(expanded = open, onDismissRequest = close) {
                    subjects.forEach { s ->
                        DropdownMenuItem(
                            text = { Text(s.name) },
                            onClick = {
                                close()
                                actions.onSubject(s.id)
                            },
                            modifier = Modifier.testTag("exam-subject-${s.id}"),
                        )
                    }
                }
            }
            OutlinedTextField(
                d.name,
                actions.onName,
                Modifier.fillMaxWidth().testTag("exam-name"),
                label = { Text("Exam name (optional)") },
                supportingText = { Text("Shown after the subject, like half-yearly") },
                singleLine = true,
                enabled = !busy,
                shape = LearnmateShapes.input,
                colors = learnmateFieldColors(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            PickerField(
                label = "Date",
                value = d.date?.let { examDateLine(it, today) }.orEmpty(),
                placeholder = "Pick a date",
                tag = "exam-date",
                enabled = !busy,
            ) { open, close ->
                if (open) DatePickerPopup(d.date, today, close) { actions.onDate(it) }
            }
        }
        is ExamDialog.ConfirmRemove -> Text(REMOVE_EXAM_BODY, color = colors.inkSoft, style = MaterialTheme.typography.bodyLarge)
    }
    d.error?.let { LearnmateAlert(it, AlertTone.Error) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        when (d) {
            is ExamDialog.Edit -> {
                if (d.examId != null) {
                    DangerButton("Remove exam", actions.onOpenRemove, enabled = !busy)
                    Spacer(Modifier.weight(1f))
                }
                GhostButton("Cancel", actions.onDismiss)
                PrimaryButton("Save", actions.onSubmit, enabled = d.canSave() && !busy)
            }
            is ExamDialog.ConfirmRemove -> {
                GhostButton("Cancel", actions.onCancelRemove)
                DangerButton("Remove exam", actions.onSubmit, enabled = !busy)
            }
        }
    }
}

/** A read-only field that opens [popup] (a menu or a dialog) when tapped. */
@Composable
internal fun PickerField(
    label: String,
    value: String,
    placeholder: String,
    tag: String,
    enabled: Boolean,
    showLabel: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    popup: @Composable (open: Boolean, close: () -> Unit) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value,
            {},
            Modifier.fillMaxWidth().testTag(tag),
            readOnly = true,
            enabled = enabled,
            label = if (showLabel) ({ Text(label) }) else null,
            placeholder = { Text(placeholder) },
            trailingIcon = trailing,
            singleLine = true,
            shape = LearnmateShapes.input,
            colors = learnmateFieldColors(),
        )
        if (enabled) Box(Modifier.matchParentSize().clickable(role = Role.Button) { open = true })
        popup(open) { open = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerPopup(
    date: LocalDate?,
    today: LocalDate,
    close: () -> Unit,
    onPick: (LocalDate) -> Unit,
) {
    val picker =
        rememberDatePickerState(
            initialSelectedDateMillis = date?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            selectableDates =
                object : SelectableDates {
                    override fun isSelectableDate(utcTimeMillis: Long) = utcDate(utcTimeMillis) >= today
                },
        )
    DatePickerDialog(
        onDismissRequest = close,
        confirmButton = {
            GhostButton("OK", {
                picker.selectedDateMillis?.let { onPick(utcDate(it)) }
                close()
            })
        },
        dismissButton = { GhostButton("Cancel", close) },
    ) {
        DatePicker(picker, showModeToggle = false)
    }
}

private fun utcDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
