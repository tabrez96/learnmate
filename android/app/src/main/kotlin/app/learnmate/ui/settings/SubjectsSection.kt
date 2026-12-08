package app.learnmate.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnmate.data.api.MaterialDto
import app.learnmate.data.api.SubjectDto
import app.learnmate.domain.fileTypeBadge
import app.learnmate.domain.materialMeta
import app.learnmate.domain.parseServerInstant
import app.learnmate.domain.subjectEmoji
import app.learnmate.ui.components.AlertTone
import app.learnmate.ui.components.DangerButton
import app.learnmate.ui.components.GhostButton
import app.learnmate.ui.components.LearnmateAlert
import app.learnmate.ui.components.PrimaryButton
import app.learnmate.ui.components.SecondaryButton
import app.learnmate.ui.components.focusRing
import app.learnmate.ui.components.learnmateFieldColors
import app.learnmate.ui.firstrun.NETWORK_ERROR
import app.learnmate.ui.theme.LearnmateShapes
import app.learnmate.ui.theme.LearnmateTheme
import java.time.ZonedDateTime

data class SubjectActions(
    val onToggle: (Long) -> Unit = {},
    val onRetryLoad: () -> Unit = {},
    val onRetryMaterials: () -> Unit = {},
    val onOpenAdd: () -> Unit = {},
    val onAddMaterial: (Long) -> Unit = {},
    val onOpenRename: (Long) -> Unit = {},
    val onOpenDeleteSubject: (Long) -> Unit = {},
    val onOpenDeleteMaterial: (Long) -> Unit = {},
    val onName: (String) -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

@Composable
internal fun Placeholder() {
    Box(Modifier.fillMaxWidth().height(48.dp).background(LearnmateTheme.colors.line, LearnmateShapes.button))
}

@Composable
fun ColumnScope.SubjectsBody(
    state: SubjectsUiState,
    actions: SubjectActions,
    now: ZonedDateTime,
) {
    val colors = LearnmateTheme.colors
    Text(SUBJECTS_INTRO, color = colors.inkSoft, style = MaterialTheme.typography.bodySmall)
    when {
        state.loading -> Placeholder()
        state.loadFailed -> {
            LearnmateAlert(NETWORK_ERROR, AlertTone.Error)
            GhostButton("Try again", actions.onRetryLoad)
        }
        state.subjects.isEmpty() -> {
            Text(NO_SUBJECTS, color = colors.inkSoft, style = MaterialTheme.typography.bodyLarge)
            SecondaryButton("+ Add subject", actions.onOpenAdd, enabled = !state.busy)
        }
        else ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.subjects.forEach { subject ->
                    val open = subject.id == state.openId
                    SubjectRow(subject, open) { actions.onToggle(subject.id) }
                    if (open) OpenSubject(subject, state, actions, now)
                }
            }
    }
}

@Composable
private fun SubjectRow(
    subject: SubjectDto,
    open: Boolean,
    onToggle: () -> Unit,
) {
    val colors = LearnmateTheme.colors
    val shape = LearnmateShapes.button
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .testTag("subject-row-${subject.id}")
            .focusRing(focused, colors.blue, shape)
            .background(colors.card, shape)
            .border(if (open) 2.dp else 1.dp, if (open) colors.blue else colors.line, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = if (open) "Close" else "Open",
                onClick = onToggle,
            ).semantics(mergeDescendants = true) {
                stateDescription = if (open) "Expanded" else "Collapsed"
                if (open) {
                    collapse {
                        onToggle()
                        true
                    }
                } else {
                    expand {
                        onToggle()
                        true
                    }
                }
            }.padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(subjectEmoji(subject.icon), fontSize = 22.sp)
        Column(Modifier.weight(1f)) {
            Text(subject.name, color = colors.ink, style = MaterialTheme.typography.titleSmall)
            Text(
                subjectSummary(subject.materialCount, subject.averagePct, subject.latestGrade?.status),
                color = colors.inkSoft,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            if (open) "▲" else "▼",
            Modifier.clearAndSetSemantics {},
            color = colors.inkSoft,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpenSubject(
    subject: SubjectDto,
    state: SubjectsUiState,
    actions: SubjectActions,
    now: ZonedDateTime,
) {
    val colors = LearnmateTheme.colors
    Row(Modifier.height(IntrinsicSize.Min).padding(start = 18.dp)) {
        Box(Modifier.width(2.dp).fillMaxHeight().background(colors.line))
        Column(Modifier.weight(1f).padding(start = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when {
                state.materialsLoading -> Placeholder()
                state.materialsFailed -> {
                    LearnmateAlert(MATERIALS_FAILED, AlertTone.Error)
                    GhostButton("Try again", actions.onRetryMaterials)
                }
                state.materials.isEmpty() -> Text(NO_MATERIAL, color = colors.inkSoft, style = MaterialTheme.typography.bodyLarge)
                else -> state.materials.forEach { m -> MaterialItem(m, now) { actions.onOpenDeleteMaterial(m.id) } }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.Center) {
                PrimaryButton("+ Add material", { actions.onAddMaterial(subject.id) }, enabled = !state.busy)
                GhostButton("Rename", { actions.onOpenRename(subject.id) }, enabled = !state.busy)
                DangerButton("Delete subject", { actions.onOpenDeleteSubject(subject.id) }, enabled = !state.busy)
            }
        }
    }
}

@Composable
private fun MaterialItem(
    m: MaterialDto,
    now: ZonedDateTime,
    onDelete: () -> Unit,
) {
    val colors = LearnmateTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.card, LearnmateShapes.button)
            .border(1.dp, colors.line, LearnmateShapes.button)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            fileTypeBadge(m.kind, m.fileTypes),
            Modifier
                .width(44.dp)
                .background(colors.blueTint, RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp, vertical = 3.dp),
            color = colors.blueText,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        )
        Column(Modifier.weight(1f)) {
            Text(m.title, color = colors.ink, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
            Text(
                materialMeta(m.kind, m.fileTypes, m.pagesTotal, parseServerInstant(m.createdAt), now),
                color = colors.inkSoft,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        GhostButton("Delete", onDelete, Modifier.testTag("material-delete-${m.id}"))
    }
}

@Composable
fun ColumnScope.SubjectDialogBody(
    d: SubjectDialog,
    busy: Boolean,
    actions: SubjectActions,
) {
    val colors = LearnmateTheme.colors
    val body = MaterialTheme.typography.bodyLarge
    when (d) {
        is SubjectDialog.Add, is SubjectDialog.Rename -> {
            val name = if (d is SubjectDialog.Add) d.name else (d as SubjectDialog.Rename).name
            OutlinedTextField(
                name,
                actions.onName,
                Modifier.fillMaxWidth().testTag("subject-name"),
                label = { Text("Name") },
                singleLine = true,
                enabled = !busy,
                shape = LearnmateShapes.input,
                colors = learnmateFieldColors(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { actions.onSubmit() }),
            )
        }
        is SubjectDialog.DeleteSubject -> Text(DELETE_SUBJECT_BODY, color = colors.inkSoft, style = body)
        is SubjectDialog.DeleteMaterial -> {
            Text("\"${d.title}\"", color = colors.ink, style = body)
            Text(DELETE_MATERIAL_BODY, color = colors.inkSoft, style = body)
        }
    }
    d.error?.let { LearnmateAlert(it, AlertTone.Error) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        GhostButton("Cancel", actions.onDismiss)
        when (d) {
            is SubjectDialog.Add -> PrimaryButton("Add subject", actions.onSubmit, enabled = validName(d.name) && !busy)
            is SubjectDialog.Rename -> PrimaryButton("Save", actions.onSubmit, enabled = validName(d.name) && !busy)
            is SubjectDialog.DeleteSubject -> DangerButton("Delete subject", actions.onSubmit, enabled = !busy)
            is SubjectDialog.DeleteMaterial -> DangerButton("Delete", actions.onSubmit, enabled = !busy)
        }
    }
}
