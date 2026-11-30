package app.learnmate.ui.material

import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.learnmate.AppContainer
import app.learnmate.data.api.MaterialDto
import app.learnmate.data.settings.Appearance
import app.learnmate.domain.fileTypeBadge
import app.learnmate.domain.gradeOf
import app.learnmate.domain.materialMeta
import app.learnmate.domain.parseServerInstant
import app.learnmate.domain.subjectEmoji
import app.learnmate.ui.components.AlertTone
import app.learnmate.ui.components.ChipTone
import app.learnmate.ui.components.GhostButton
import app.learnmate.ui.components.LearnmateAlert
import app.learnmate.ui.components.LearnmateCard
import app.learnmate.ui.components.LearnmateChip
import app.learnmate.ui.components.LearnmateDialogHost
import app.learnmate.ui.components.LearnmateTopBar
import app.learnmate.ui.components.LibraryRow
import app.learnmate.ui.components.NewSubjectTile
import app.learnmate.ui.components.PrimaryButton
import app.learnmate.ui.components.SecondaryButton
import app.learnmate.ui.components.SegmentedControl
import app.learnmate.ui.components.SubjectTile
import app.learnmate.ui.components.SubjectTileGroup
import app.learnmate.ui.components.ThemeSwitch
import app.learnmate.ui.components.learnmateFieldColors
import app.learnmate.ui.home.gradeChip
import app.learnmate.ui.theme.LearnmateShapes
import app.learnmate.ui.theme.LearnmateSpacing
import app.learnmate.ui.theme.LearnmateTheme
import app.learnmate.ui.theme.pageBackground
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

private const val SERVER_ERROR = "Couldn't reach the server. Check the connection and try again."
private const val MATERIAL_ERROR = "Couldn't load the material. Check the connection and try again."

@Composable
fun TodaysMaterialScreen(
    state: TodaysMaterialUiState,
    dark: Boolean,
    now: ZonedDateTime,
    onDarkChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onSelectSubject: (Long) -> Unit,
    onToggleMaterial: (Long) -> Unit,
    onChaptersChange: (String) -> Unit,
    onAddSubject: () -> Unit,
    onAddSubjectNameChange: (String) -> Unit,
    onSaveSubject: () -> Unit,
    onDismissAddSubject: () -> Unit,
    onContinue: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LearnmateTheme.colors
    LearnmateDialogHost(
        title = if (state.addSubjectOpen) "New subject" else null,
        onDismiss = onDismissAddSubject,
        content = {
            Column(modifier.fillMaxSize().pageBackground(colors.paper, LearnmateTheme.surfaces)) {
                LearnmateTopBar(leading = {
                    GhostButton("← Back", onBack)
                    Text("Today's material", color = colors.ink, style = MaterialTheme.typography.titleMedium)
                }) {
                    ThemeSwitch(dark, onDarkChange)
                }
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = LearnmateSpacing.screenPaddingVertical, horizontal = LearnmateSpacing.screenPaddingHorizontal),
                    verticalArrangement = Arrangement.spacedBy(LearnmateSpacing.blockGap),
                ) {
                    Header(state)
                    Body(state, now, onSelectSubject, onToggleMaterial, onChaptersChange, onAddSubject, onRetry)
                    state.alert?.let { Alert(it) }
                    Footer(state, onContinue)
                }
            }
        },
    ) {
        AddSubjectDialog(state, onAddSubjectNameChange, onSaveSubject, onDismissAddSubject)
    }
}

@Composable
private fun Header(state: TodaysMaterialUiState) {
    val colors = LearnmateTheme.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                titleFor(state.childName),
                Modifier.semantics { heading() },
                color = colors.ink,
                style = MaterialTheme.typography.headlineLarge,
            )
            Text(
                "Pick a subject, then its material. You can add something new too.",
                color = colors.inkSoft,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        // Test only is wired by a later change; the control stays on "Learn and test".
        SegmentedControl(listOf("Learn and test", "Test only"), selectedIndex = 0, onSelect = {})
    }
}

@Composable
private fun Body(
    state: TodaysMaterialUiState,
    now: ZonedDateTime,
    onSelectSubject: (Long) -> Unit,
    onToggleMaterial: (Long) -> Unit,
    onChaptersChange: (String) -> Unit,
    onAddSubject: () -> Unit,
    onRetry: () -> Unit,
) {
    val colors = LearnmateTheme.colors
    if (state.loadFailed) {
        LearnmateAlert(SERVER_ERROR, AlertTone.Error)
        SecondaryButton("Try again", onRetry)
        return
    }
    if (state.loading) return
    Text("1. Subject", color = colors.inkSoft, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
    SubjectTileGroup {
        state.subjects.forEach { s ->
            val grade = s.latestGrade?.let { gradeOf(it.scorePct, it.band, it.status == "missed") }
            SubjectTile(
                icon = subjectEmoji(s.icon),
                name = s.name,
                materialCount = s.materialCount,
                latestGrade = gradeChip(grade)?.first,
                selected = s.id == state.selectedSubjectId,
                onClick = { onSelectSubject(s.id) },
                compact = true,
            )
        }
        NewSubjectTile(onAddSubject, compact = true)
    }
    val subject = state.selectedSubject ?: return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        MaterialCard(state, subject.name, now, onToggleMaterial, onRetry, Modifier.weight(1f))
        AddMaterialCard(state, subject.name, onChaptersChange, Modifier.weight(1f))
    }
}

@Composable
private fun CardTitle(text: String) {
    Text(text, Modifier.semantics { heading() }, color = LearnmateTheme.colors.ink, style = MaterialTheme.typography.titleLarge)
}

@Composable
private fun MaterialCard(
    state: TodaysMaterialUiState,
    subjectName: String,
    now: ZonedDateTime,
    onToggle: (Long) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier,
) {
    val colors = LearnmateTheme.colors
    LearnmateCard(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            CardTitle("2. $subjectName material")
            val n = state.checkedReadyIds.size
            if (n >= 1) LearnmateChip("$n selected", ChipTone.Blue)
        }
        when {
            state.materialsFailed -> {
                LearnmateAlert(MATERIAL_ERROR, AlertTone.Error)
                SecondaryButton("Try again", onRetry)
            }
            state.materials.isEmpty() && !state.materialsLoading ->
                Text(
                    "No $subjectName material yet. Add some on the right.",
                    color = colors.inkSoft,
                    style = MaterialTheme.typography.bodyLarge,
                )
            else ->
                Column(verticalArrangement = Arrangement.spacedBy(LearnmateSpacing.base * 2.5f)) {
                    state.materials.forEach { m -> MaterialRow(m, m.id in state.checkedMaterialIds, now, onToggle) }
                }
        }
    }
}

@Composable
private fun MaterialRow(
    m: MaterialDto,
    checked: Boolean,
    now: ZonedDateTime,
    onToggle: (Long) -> Unit,
) {
    LibraryRow(
        fileType = fileTypeBadge(m.kind, m.fileTypes),
        name = m.title,
        meta = materialMeta(m.kind, m.fileTypes, m.pagesTotal, parseServerInstant(m.createdAt), now),
        checked = checked,
        onCheckedChange = { onToggle(m.id) },
        enabled = m.status == "ready",
    ) {
        val result = m.lastResult
        when {
            m.status == "reading" -> LearnmateChip("Reading...", ChipTone.Blue)
            m.status == "failed" -> LearnmateChip("Couldn't read", ChipTone.Bad)
            result != null -> gradeChip(gradeOf(result.scorePct, result.band, false))?.let { (text, tone) -> LearnmateChip(text, tone) }
            else -> LearnmateChip("New", ChipTone.Missed)
        }
    }
}

@Composable
private fun AddMaterialCard(
    state: TodaysMaterialUiState,
    subjectName: String,
    onChaptersChange: (String) -> Unit,
    modifier: Modifier,
) {
    val colors = LearnmateTheme.colors
    LearnmateCard(modifier) {
        CardTitle("Add new $subjectName material")
        // Upload and the Classroom link are drawn only; a later change wires them.
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 90.dp)
                .clip(LearnmateShapes.tile)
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
        FieldLabel("Google Classroom link")
        OutlinedTextField(
            value = "",
            onValueChange = {},
            Modifier.fillMaxWidth(),
            readOnly = true,
            singleLine = true,
            placeholder = { Text("Paste a class or assignment link", color = colors.inkSoft) },
            shape = LearnmateShapes.input,
            colors = learnmateFieldColors(),
        )
        FieldLabel("Chapters to focus on (optional)")
        OutlinedTextField(
            value = state.chaptersText,
            onValueChange = onChaptersChange,
            Modifier.fillMaxWidth(),
            singleLine = true,
            shape = LearnmateShapes.input,
            colors = learnmateFieldColors(),
        )
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, color = LearnmateTheme.colors.ink, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
}

@Composable
private fun Alert(alert: S02Alert) {
    val modifier = Modifier.fillMaxWidth().testTag("s02-alert")
    when (alert) {
        is S02Alert.Budget -> LearnmateAlert(alert.message, AlertTone.Warning, modifier, title = "AI budget reached")
        is S02Alert.Failed -> LearnmateAlert(alert.message, AlertTone.Error, modifier)
    }
}

@Composable
private fun Footer(
    state: TodaysMaterialUiState,
    onContinue: () -> Unit,
) {
    if (state.loading || state.loadFailed) return
    val noSubjects = state.subjects.isEmpty()
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (noSubjects) Arrangement.End else Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!noSubjects) {
            // Recap is wired by a later change.
            Text(
                "Nothing new today: recap an earlier chapter",
                Modifier.padding(start = 14.dp),
                color = LearnmateTheme.colors.blueText,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            )
        }
        PrimaryButton("Continue", onContinue, Modifier.width(240.dp).testTag("continue"), enabled = state.canContinue)
    }
}

@Composable
private fun AddSubjectDialog(
    state: TodaysMaterialUiState,
    onNameChange: (String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    OutlinedTextField(
        value = state.addSubjectName,
        onValueChange = onNameChange,
        Modifier.fillMaxWidth(),
        label = { Text("Subject name") },
        singleLine = true,
        isError = state.addSubjectError != null,
        supportingText = state.addSubjectError?.let { { Text(it) } },
        shape = LearnmateShapes.input,
        colors = learnmateFieldColors(),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
        GhostButton("Cancel", onCancel)
        PrimaryButton("Add subject", onSave, enabled = !state.addingSubject)
    }
}

@Composable
fun TodaysMaterialRoute(
    container: AppContainer,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val controller =
        remember {
            TodaysMaterialController(
                container.subjectRepository,
                container.materialRepository,
                container.sessionRepository,
                container.familyRepository,
                scope,
            )
        }
    LaunchedEffect(controller) { controller.load() }
    val state by controller.state.collectAsState()
    val appearance by container.appearanceRepository.appearance.collectAsState(initial = null)
    val systemDark = isSystemInDarkTheme()
    TodaysMaterialScreen(
        state = state,
        dark = appearance?.isDark(systemDark) ?: systemDark,
        now = remember { ZonedDateTime.now() },
        onDarkChange = { scope.launch { container.appearanceRepository.setAppearance(if (it) Appearance.Dark else Appearance.Light) } },
        onBack = onBack,
        onSelectSubject = controller::selectSubject,
        onToggleMaterial = controller::toggleMaterial,
        onChaptersChange = controller::setChapters,
        onAddSubject = controller::openAddSubject,
        onAddSubjectNameChange = controller::setAddSubjectName,
        onSaveSubject = controller::saveSubject,
        onDismissAddSubject = controller::dismissAddSubject,
        onContinue = { controller.continueSession(onContinue) },
        onRetry = controller::retry,
    )
}
