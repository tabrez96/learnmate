package app.learnmate.ui.material

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.learnmate.AppContainer
import app.learnmate.data.api.ChapterDto
import app.learnmate.data.api.MaterialDto
import app.learnmate.data.classroom.ClassroomAuthResult
import app.learnmate.data.materials.uploadFile
import app.learnmate.data.settings.Appearance
import app.learnmate.domain.WORD_MIME
import app.learnmate.domain.couldntReadFix
import app.learnmate.domain.fileTypeBadge
import app.learnmate.domain.gradeOf
import app.learnmate.domain.lastStudied
import app.learnmate.domain.materialMeta
import app.learnmate.domain.parseServerInstant
import app.learnmate.domain.subjectEmoji
import app.learnmate.domain.uploadMeta
import app.learnmate.domain.uploadProgress
import app.learnmate.domain.uploadProgressText
import app.learnmate.ui.components.AlertTone
import app.learnmate.ui.components.ChipTone
import app.learnmate.ui.components.GhostButton
import app.learnmate.ui.components.LearnmateAlert
import app.learnmate.ui.components.LearnmateCard
import app.learnmate.ui.components.LearnmateChip
import app.learnmate.ui.components.LearnmateDialogHost
import app.learnmate.ui.components.LearnmateProgressBar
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
import app.learnmate.ui.components.optionSurface
import app.learnmate.ui.home.gradeChip
import app.learnmate.ui.theme.LearnmateShapes
import app.learnmate.ui.theme.LearnmateSpacing
import app.learnmate.ui.theme.LearnmateTheme
import app.learnmate.ui.theme.pageBackground
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private val PhotoStamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")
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
    onTakePhoto: () -> Unit,
    onChooseFiles: () -> Unit,
    onAddSubject: () -> Unit,
    onAddSubjectNameChange: (String) -> Unit,
    onSaveSubject: () -> Unit,
    onDismissAddSubject: () -> Unit,
    onContinue: () -> Unit,
    onRetry: () -> Unit,
    onSelectMode: (S02Mode) -> Unit,
    onToggleChapter: (Long) -> Unit,
    onPickRecapChapter: (Long) -> Unit,
    onQuestionCountChange: (Int) -> Unit,
    onClassroomLinkChange: (String) -> Unit = {},
    onAddClassroomLink: () -> Unit = {},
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
                    Header(state, onSelectMode)
                    Body(
                        state,
                        now,
                        BodyActions(
                            onSelectSubject,
                            onToggleMaterial,
                            onChaptersChange,
                            onTakePhoto,
                            onChooseFiles,
                            onAddSubject,
                            onRetry,
                            onSelectMode,
                            onToggleChapter,
                            onPickRecapChapter,
                            onQuestionCountChange,
                            onContinue,
                            onClassroomLinkChange,
                            onAddClassroomLink,
                        ),
                    )
                    state.alert?.let { Alert(it) }
                    if (state.mode == S02Mode.Learn) Footer(state, onContinue, onSelectMode)
                }
            }
        },
    ) {
        AddSubjectDialog(state, onAddSubjectNameChange, onSaveSubject, onDismissAddSubject)
    }
}

@Composable
private fun Header(
    state: TodaysMaterialUiState,
    onSelectMode: (S02Mode) -> Unit,
) {
    val colors = LearnmateTheme.colors
    val (title, subtitle) = headerFor(state.mode, state.childName)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                Modifier.semantics { heading() },
                color = colors.ink,
                style = MaterialTheme.typography.headlineLarge,
            )
            Text(subtitle, color = colors.inkSoft, style = MaterialTheme.typography.bodyLarge)
        }
        if (state.mode != S02Mode.Recap) {
            SegmentedControl(
                listOf("Learn and test", "Test only"),
                selectedIndex = if (state.mode == S02Mode.TestOnly) 1 else 0,
                onSelect = { onSelectMode(if (it == 1) S02Mode.TestOnly else S02Mode.Learn) },
                Modifier.testTag("mode-control"),
            )
        }
    }
}

private class BodyActions(
    val onSelectSubject: (Long) -> Unit,
    val onToggleMaterial: (Long) -> Unit,
    val onChaptersChange: (String) -> Unit,
    val onTakePhoto: () -> Unit,
    val onChooseFiles: () -> Unit,
    val onAddSubject: () -> Unit,
    val onRetry: () -> Unit,
    val onSelectMode: (S02Mode) -> Unit,
    val onToggleChapter: (Long) -> Unit,
    val onPickRecapChapter: (Long) -> Unit,
    val onQuestionCountChange: (Int) -> Unit,
    val onContinue: () -> Unit,
    val onClassroomLinkChange: (String) -> Unit,
    val onAddClassroomLink: () -> Unit,
)

@Composable
private fun Body(
    state: TodaysMaterialUiState,
    now: ZonedDateTime,
    a: BodyActions,
) {
    val colors = LearnmateTheme.colors
    if (state.loadFailed) {
        LearnmateAlert(SERVER_ERROR, AlertTone.Error)
        SecondaryButton("Try again", a.onRetry)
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
                onClick = { a.onSelectSubject(s.id) },
                compact = true,
            )
        }
        NewSubjectTile(a.onAddSubject, compact = true)
    }
    val subject = state.selectedSubject ?: return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        when (state.mode) {
            S02Mode.Learn -> {
                MaterialCard(state, subject.name, now, a.onToggleMaterial, a.onRetry, Modifier.weight(1f))
                AddMaterialCard(
                    state,
                    subject.name,
                    a.onChaptersChange,
                    a.onTakePhoto,
                    a.onChooseFiles,
                    a.onClassroomLinkChange,
                    a.onAddClassroomLink,
                    Modifier.weight(1f),
                )
            }
            else -> {
                val empty = state.nothingToTest && !state.materialsLoading && !state.materialsFailed
                ChaptersCard(state, subject.name, now, empty, a, Modifier.weight(1f))
                if (!empty) {
                    Column(Modifier.weight(0.64f), verticalArrangement = Arrangement.spacedBy(LearnmateSpacing.blockGap)) {
                        if (state.mode == S02Mode.TestOnly) {
                            QuestionCountCard(state.questionCount, a.onQuestionCountChange)
                        } else {
                            state.recapSuggestion?.let {
                                LearnmateAlert(
                                    "${it.chapter.name} has the lowest recent grade in ${subject.name}.",
                                    AlertTone.Info,
                                    Modifier.fillMaxWidth().testTag("recap-suggestion"),
                                    title = "Suggested:",
                                )
                            }
                        }
                        TodayWillBeCard(state, subject.name, a.onContinue, a.onSelectMode)
                    }
                }
            }
        }
    }
}

@Composable
private fun ChaptersCard(
    state: TodaysMaterialUiState,
    subjectName: String,
    now: ZonedDateTime,
    empty: Boolean,
    a: BodyActions,
    modifier: Modifier,
) {
    val colors = LearnmateTheme.colors
    val testOnly = state.mode == S02Mode.TestOnly
    LearnmateCard(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            CardTitle("2. $subjectName chapters")
            val n = state.pickedTestChapters.size
            if (testOnly && n >= 1) LearnmateChip("$n selected", ChipTone.Blue)
        }
        when {
            state.materialsFailed -> {
                LearnmateAlert(MATERIAL_ERROR, AlertTone.Error)
                SecondaryButton("Try again", a.onRetry)
            }
            empty -> {
                Text("Nothing to test in $subjectName yet", color = colors.inkSoft, style = MaterialTheme.typography.bodyLarge)
                GhostButton("Learn and test", { a.onSelectMode(S02Mode.Learn) }, Modifier.testTag("back-to-learn"))
            }
            testOnly ->
                Column(verticalArrangement = Arrangement.spacedBy(LearnmateSpacing.base * 2.5f)) {
                    state.testGroups.forEach { (material, chapters) ->
                        Text(
                            material.title,
                            color = colors.inkSoft,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                        chapters.forEach { c ->
                            val r = c.lastResult
                            ChapterRow(
                                c,
                                if (r != null) "Last studied ${lastStudied(parseServerInstant(r.at), now)}" else "Not studied yet",
                                c.id in state.testChapterIds,
                                "chapter-${c.id}",
                                a.onToggleChapter,
                            )
                        }
                    }
                }
            else ->
                Column(verticalArrangement = Arrangement.spacedBy(LearnmateSpacing.base * 2.5f)) {
                    state.recapChoices.forEach { (c, material) ->
                        val at = lastStudied(parseServerInstant(c.lastResult!!.at), now)
                        ChapterRow(
                            c,
                            "${material.title} · last studied $at",
                            c.id == state.recapChapterId,
                            "recap-${c.id}",
                            a.onPickRecapChapter,
                        )
                    }
                }
        }
    }
}

@Composable
private fun ChapterRow(
    chapter: ChapterDto,
    meta: String,
    checked: Boolean,
    tag: String,
    onToggle: (Long) -> Unit,
) {
    LibraryRow(
        fileType = null,
        name = chapter.name,
        meta = meta,
        checked = checked,
        onCheckedChange = { onToggle(chapter.id) },
        modifier = Modifier.testTag(tag),
    ) {
        val r = chapter.lastResult
        if (r != null) {
            gradeChip(gradeOf(r.scorePct, r.band, false))?.let { (text, tone) -> LearnmateChip(text, tone) }
        } else {
            LearnmateChip("New", ChipTone.Missed)
        }
    }
}

@Composable
private fun QuestionCountCard(
    count: Int,
    onChange: (Int) -> Unit,
) {
    val options = listOf(5, 10, 15)
    LearnmateCard {
        CardTitle("How many questions?")
        SegmentedControl(
            options.map { it.toString() },
            selectedIndex = options.indexOf(count),
            onSelect = { onChange(options[it]) },
            Modifier.fillMaxWidth().testTag("question-count"),
        )
        Text(
            "Questions are shared across the chapters you pick.",
            color = LearnmateTheme.colors.inkSoft,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun TodayWillBeCard(
    state: TodaysMaterialUiState,
    subjectName: String,
    onContinue: () -> Unit,
    onSelectMode: (S02Mode) -> Unit,
) {
    val recap = state.mode == S02Mode.Recap
    LearnmateCard {
        CardTitle("Today will be")
        Text(
            if (recap) {
                recapSummary(state.pickedRecapChapter?.chapter?.name)
            } else {
                testOnlySummary(state.questionCount, subjectName, state.pickedTestChapters.map { it.name })
            },
            color = LearnmateTheme.colors.ink,
            style = MaterialTheme.typography.bodyLarge,
        )
        PrimaryButton("Continue", onContinue, Modifier.fillMaxWidth().testTag("continue"), enabled = state.canContinue)
        if (recap) {
            GhostButton("Add new material instead", { onSelectMode(S02Mode.Learn) }, Modifier.fillMaxWidth().testTag("add-new-instead"))
        }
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
    onTakePhoto: () -> Unit,
    onChooseFiles: () -> Unit,
    onClassroomLinkChange: (String) -> Unit,
    onAddClassroomLink: () -> Unit,
    modifier: Modifier,
) {
    val colors = LearnmateTheme.colors
    var menuOpen by remember { mutableStateOf(false) }
    LearnmateCard(modifier) {
        CardTitle("Add new $subjectName material")
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 90.dp)
                .clip(LearnmateShapes.tile)
                .clickable(role = Role.Button, onClickLabel = "Add files") { menuOpen = true }
                .testTag("upload-area")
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
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Take a photo") },
                    onClick = {
                        menuOpen = false
                        onTakePhoto()
                    },
                    modifier = Modifier.testTag("take-photo"),
                )
                DropdownMenuItem(
                    text = { Text("Choose files") },
                    onClick = {
                        menuOpen = false
                        onChooseFiles()
                    },
                    modifier = Modifier.testTag("choose-files"),
                )
            }
        }
        state.visibleUploads.forEach { row ->
            UploadRowView(row, subjectName)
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
        FieldLabel("Google Classroom link")
        OutlinedTextField(
            value = state.classroomLink,
            onValueChange = onClassroomLinkChange,
            Modifier.fillMaxWidth().testTag("classroom-link"),
            readOnly = state.classroomBusy,
            singleLine = true,
            isError = state.classroomError != null,
            placeholder = { Text("Paste a class or assignment link", color = colors.inkSoft) },
            trailingIcon =
                when {
                    state.classroomBusy -> {
                        {
                            Text(
                                "Adding...",
                                Modifier.padding(end = 16.dp),
                                color = colors.inkSoft,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    state.classroomLink.isNotBlank() && !state.classroomBlocked -> {
                        { GhostButton("Add", onAddClassroomLink, Modifier.testTag("classroom-add")) }
                    }
                    else -> null
                },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { onAddClassroomLink() }),
            shape = LearnmateShapes.input,
            colors = learnmateFieldColors(),
        )
        state.classroomError?.let { LearnmateAlert(it, AlertTone.Error, Modifier.fillMaxWidth().testTag("classroom-error")) }
        if (state.classroomBlocked) {
            LearnmateAlert(CLASSROOM_BLOCKED, AlertTone.Warning, Modifier.fillMaxWidth().testTag("classroom-blocked"))
        }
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
internal fun UploadRowView(
    row: UploadRow,
    subjectName: String,
) {
    val colors = LearnmateTheme.colors
    val m = row.material
    val reading = row.rejected == null && (m == null || m.status == "reading")
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .optionSurface(LearnmateShapes.button, colors.card, false, colors.blue, colors.line)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("upload-row-${row.key}"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (row.classroom) fileTypeBadge("classroom", emptyList()) else fileTypeBadge("upload", listOf(row.mimeType)),
            Modifier
                .width(44.dp)
                .background(colors.blueTint, RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp, vertical = 3.dp),
            color = colors.blueText,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        )
        Column(Modifier.weight(1f)) {
            Text(
                if (row.classroom) m?.title ?: row.fileName else row.fileName,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyLarge,
            )
            when {
                !reading ->
                    Text(
                        if (row.classroom) "$subjectName from Google Classroom" else uploadMeta(subjectName, row.mimeType),
                        color = colors.inkSoft,
                        style = MaterialTheme.typography.bodySmall,
                    )
                m == null -> {
                    Text("Uploading...", color = colors.inkSoft, style = MaterialTheme.typography.bodySmall)
                    LearnmateProgressBar(0f, Modifier.padding(top = 6.dp))
                }
                else -> {
                    Text(uploadProgressText(m.pagesRead, m.pagesTotal), color = colors.inkSoft, style = MaterialTheme.typography.bodySmall)
                    LearnmateProgressBar(uploadProgress(m.pagesRead, m.pagesTotal), Modifier.padding(top = 6.dp))
                }
            }
        }
        when {
            row.failed -> LearnmateChip("Couldn't read", ChipTone.Bad)
            row.ready -> LearnmateChip("Ready", ChipTone.Ok)
            else -> LearnmateChip("Reading...", ChipTone.Blue)
        }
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
    onSelectMode: (S02Mode) -> Unit,
) {
    if (state.loading || state.loadFailed) return
    val noSubjects = state.subjects.isEmpty()
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (noSubjects) Arrangement.End else Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!noSubjects) {
            Text(
                "Nothing new today: recap an earlier chapter",
                Modifier
                    .clip(LearnmateShapes.button)
                    .clickable(role = Role.Button) { onSelectMode(S02Mode.Recap) }
                    .testTag("recap-link")
                    .padding(horizontal = 14.dp, vertical = 8.dp),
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
    val context = LocalContext.current
    val resolver = context.contentResolver
    var photoUri by rememberSaveable { mutableStateOf<Uri?>(null) }

    // Saved when a picker opens: the activity may be recreated before the result comes back.
    var pendingSubject by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingChapters by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingLink by rememberSaveable { mutableStateOf<String?>(null) }

    // Consent keeps its own snapshot: file pickers overwrite the pending values above.
    var consentSubject by rememberSaveable { mutableStateOf<Long?>(null) }
    var consentChapters by rememberSaveable { mutableStateOf<String?>(null) }
    val authorizer = container.classroomAuthorizer
    val controller =
        remember {
            TodaysMaterialController(
                container.subjectRepository,
                container.materialRepository,
                container.sessionRepository,
                container.familyRepository,
                scope,
                container.handOverDrafts,
            )
        }
    LaunchedEffect(controller) { controller.load() }
    val pickFiles =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            controller.upload(uris.map { resolver.uploadFile(it) }, pendingSubject, pendingChapters)
        }
    val takePhoto =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
            val uri = photoUri
            if (saved && uri != null) controller.upload(listOf(resolver.uploadFile(uri)), pendingSubject, pendingChapters)
        }
    val consent =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
            val link = pendingLink ?: return@rememberLauncherForActivityResult
            controller.onClassroomAuth(authorizer.fromConsent(res.resultCode, res.data), link, consentSubject, consentChapters)
        }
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
        onTakePhoto = {
            val dir = File(context.cacheDir, "uploads").apply { mkdirs() }
            val file = File(dir, "photo-${PhotoStamp.format(LocalDateTime.now())}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.uploads", file)
            photoUri = uri
            pendingSubject = state.selectedSubjectId
            pendingChapters = state.chaptersText
            try {
                takePhoto.launch(uri)
            } catch (_: ActivityNotFoundException) {
                controller.showError("No camera app found. Use Choose files instead.")
            }
        },
        onChooseFiles = {
            pendingSubject = state.selectedSubjectId
            pendingChapters = state.chaptersText
            pickFiles.launch(arrayOf("image/*", "application/pdf", WORD_MIME))
        },
        onAddSubject = controller::openAddSubject,
        onAddSubjectNameChange = controller::setAddSubjectName,
        onSaveSubject = controller::saveSubject,
        onDismissAddSubject = controller::dismissAddSubject,
        onContinue = { controller.continueSession(onContinue) },
        onRetry = controller::retry,
        onSelectMode = controller::setMode,
        onToggleChapter = controller::toggleChapter,
        onPickRecapChapter = controller::pickRecapChapter,
        onQuestionCountChange = controller::setQuestionCount,
        onClassroomLinkChange = controller::setClassroomLink,
        onAddClassroomLink = {
            val s = controller.state.value
            if (controller.startClassroom()) {
                val link = s.classroomLink.trim()
                pendingLink = link
                // Locals: the picker may overwrite the pending values while authorize() runs.
                val subject = s.selectedSubjectId
                val chapters = s.chaptersText
                consentSubject = subject
                consentChapters = chapters
                scope.launch {
                    when (val r = authorizer.authorize()) {
                        is ClassroomAuthResult.NeedsConsent ->
                            try {
                                consent.launch(r.request)
                            } catch (_: ActivityNotFoundException) {
                                controller.onClassroomAuth(ClassroomAuthResult.Blocked, link, subject, chapters)
                            }
                        else -> controller.onClassroomAuth(r, link, subject, chapters)
                    }
                }
            }
        },
    )
}
