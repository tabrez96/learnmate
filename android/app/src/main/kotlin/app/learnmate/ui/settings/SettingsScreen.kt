package app.learnmate.ui.settings

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.learnmate.AppContainer
import app.learnmate.data.classroom.ClassroomAuthResult
import app.learnmate.data.materials.uploadFile
import app.learnmate.data.settings.Appearance
import app.learnmate.domain.WORD_MIME
import app.learnmate.ui.components.AlertTone
import app.learnmate.ui.components.ChipTone
import app.learnmate.ui.components.DangerButton
import app.learnmate.ui.components.GhostButton
import app.learnmate.ui.components.LearnmateAlert
import app.learnmate.ui.components.LearnmateCard
import app.learnmate.ui.components.LearnmateChip
import app.learnmate.ui.components.LearnmateDialogHost
import app.learnmate.ui.components.LearnmateToggle
import app.learnmate.ui.components.LearnmateTopBar
import app.learnmate.ui.components.PasswordField
import app.learnmate.ui.components.PrimaryButton
import app.learnmate.ui.components.SecondaryButton
import app.learnmate.ui.components.SegmentedControl
import app.learnmate.ui.components.SideNav
import app.learnmate.ui.components.SideNavItem
import app.learnmate.ui.components.TelegramLine
import app.learnmate.ui.components.ThemeSwitch
import app.learnmate.ui.components.learnmateFieldColors
import app.learnmate.ui.firstrun.againError
import app.learnmate.ui.firstrun.connectedLine
import app.learnmate.ui.firstrun.passwordError
import app.learnmate.ui.theme.LearnmateShapes
import app.learnmate.ui.theme.LearnmateSpacing
import app.learnmate.ui.theme.LearnmateTheme
import app.learnmate.ui.theme.pageBackground
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

data class SettingsDialogActions(
    val onDismiss: () -> Unit = {},
    val onCurrent: (String) -> Unit = {},
    val onPassword: (String) -> Unit = {},
    val onAgain: (String) -> Unit = {},
    val onCode: (String) -> Unit = {},
    val onUseCode: (Boolean) -> Unit = {},
    val onSendCode: () -> Unit = {},
    val onSubmitChange: () -> Unit = {},
    val onDeletePassword: (String) -> Unit = {},
    val onSubmitDelete: () -> Unit = {},
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    appearance: Appearance,
    dark: Boolean,
    onDarkChange: (Boolean) -> Unit,
    onAppearance: (Appearance) -> Unit,
    onBack: () -> Unit,
    onRetryLoad: () -> Unit,
    onSendTest: () -> Unit,
    onConnectTelegram: () -> Unit,
    onOutsideBooks: (Boolean) -> Unit,
    onOpenChangePassword: () -> Unit,
    onOpenDelete: () -> Unit,
    dialogActions: SettingsDialogActions,
    subjects: SubjectsUiState = SubjectsUiState(loading = false),
    subjectActions: SubjectActions = SubjectActions(),
    now: ZonedDateTime = ZonedDateTime.now(),
    exams: ExamsUiState = ExamsUiState(loading = false),
    examActions: ExamActions = ExamActions(),
    addMaterial: AddMaterialUiState = AddMaterialUiState(),
    addMaterialActions: AddMaterialActions = AddMaterialActions(),
    modifier: Modifier = Modifier,
) {
    val colors = LearnmateTheme.colors
    val scope = rememberCoroutineScope()
    val requesters = remember { SettingsSection.entries.associateWith { BringIntoViewRequester() } }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val dialogTitle =
        when (state.dialog) {
            is SettingsDialog.ChangePassword -> "Change fallback password"
            is SettingsDialog.DeleteData -> deleteTitle(state.family?.childName)
            null -> null
        } ?: subjects.dialog?.title() ?: exams.dialog?.title() ?: addMaterial.takeIf { it.open }?.title()
    val otherDialog = state.dialog != null || subjects.dialog != null || exams.dialog != null
    LearnmateDialogHost(
        title = dialogTitle,
        onDismiss = {
            when {
                state.dialog != null -> dialogActions.onDismiss()
                subjects.dialog != null -> subjectActions.onDismiss()
                exams.dialog is ExamDialog.ConfirmRemove -> examActions.onCancelRemove()
                exams.dialog != null -> examActions.onDismiss()
                else -> addMaterialActions.onDismiss()
            }
        },
        onClose = if (!otherDialog && addMaterial.open && addMaterial.newSubject == null) addMaterialActions.onDismiss else null,
        content = {
            Column(modifier.fillMaxSize().pageBackground(colors.paper, LearnmateTheme.surfaces)) {
                LearnmateTopBar(leading = {
                    GhostButton("← Home", onBack)
                    Text("Settings", color = colors.ink, style = MaterialTheme.typography.titleLarge)
                }) {
                    ThemeSwitch(dark, onDarkChange)
                }
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val compact = maxWidth < 720.dp
                    val padding =
                        Modifier.padding(
                            vertical = LearnmateSpacing.screenPaddingVertical,
                            horizontal = LearnmateSpacing.screenPaddingHorizontal,
                        )
                    val nav: @Composable () -> Unit = {
                        LearnmateCard {
                            SideNav(
                                items = SettingsSection.entries.map { SideNavItem(it.label) },
                                selectedIndex = selected,
                                onSelect = { i ->
                                    selected = i
                                    scope.launch { requesters.getValue(SettingsSection.entries[i]).bringIntoView() }
                                },
                            )
                        }
                    }
                    val section: @Composable (SettingsSection) -> Unit = { s ->
                        val addSubject: (@Composable () -> Unit)? =
                            if (s == SettingsSection.Subjects && !subjects.loading && !subjects.loadFailed &&
                                subjects.subjects.isNotEmpty()
                            ) {
                                { SecondaryButton("+ Add subject", subjectActions.onOpenAdd, enabled = !subjects.busy) }
                            } else {
                                null
                            }
                        val addExam: (@Composable () -> Unit)? =
                            if (s == SettingsSection.ExamDates) {
                                {
                                    GhostButton(
                                        "+ Add exam",
                                        examActions.onOpenAdd,
                                        enabled = !exams.busy && !exams.loading && !exams.loadFailed && subjects.subjects.isNotEmpty(),
                                    )
                                }
                            } else {
                                addSubject
                            }
                        SectionCard(s, state, Modifier.bringIntoViewRequester(requesters.getValue(s)), addExam) {
                            when (s) {
                                SettingsSection.Appearance -> AppearanceBody(appearance, onAppearance)
                                SettingsSection.Telegram -> TelegramBody(state, onSendTest, onConnectTelegram)
                                SettingsSection.PinAndPassword -> PinBody(state, onOpenChangePassword)
                                SettingsSection.Subjects -> SubjectsBody(subjects, subjectActions, now)
                                SettingsSection.ExamDates -> ExamsBody(exams, examActions, now.toLocalDate())
                                SettingsSection.Mentor -> MentorBody(state, onOutsideBooks)
                                SettingsSection.DeleteData -> DeleteBody(state, onOpenDelete)
                            }
                        }
                    }
                    val loadError: @Composable () -> Unit = {
                        if (state.loadFailed) {
                            LearnmateAlert(state.error.orEmpty(), AlertTone.Error)
                            GhostButton("Try again", onRetryLoad)
                        }
                    }
                    if (compact) {
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(padding),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            nav()
                            loadError()
                            SettingsSection.entries.forEach { section(it) }
                        }
                    } else {
                        Row(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(padding),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                        ) {
                            nav()
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                loadError()
                                MiddleSections.forEach { section(it) }
                            }
                            Column(Modifier.weight(1.15f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                section(SettingsSection.Subjects)
                                section(SettingsSection.ExamDates)
                            }
                        }
                    }
                }
            }
        },
        dialog = {
            when (val d = state.dialog) {
                is SettingsDialog.ChangePassword -> ChangePasswordDialog(d, state.busy, dialogActions)
                is SettingsDialog.DeleteData -> DeleteDialog(d, state.busy, dialogActions)
                null -> Unit
            }
            if (state.dialog == null) subjects.dialog?.let { SubjectDialogBody(it, subjects.busy || subjects.loading, subjectActions) }
            if (state.dialog == null && subjects.dialog == null) {
                exams.dialog?.let { ExamDialogBody(it, subjects.subjects, exams.busy || exams.loading, now.toLocalDate(), examActions) }
            }
            if (!otherDialog && addMaterial.open) AddMaterialDialogBody(addMaterial, addMaterialActions)
        },
    )
}

private val MiddleSections =
    listOf(
        SettingsSection.Appearance,
        SettingsSection.Telegram,
        SettingsSection.PinAndPassword,
        SettingsSection.Mentor,
        SettingsSection.DeleteData,
    )

@Composable
private fun SectionCard(
    section: SettingsSection,
    state: SettingsUiState,
    modifier: Modifier,
    action: (@Composable () -> Unit)?,
    body: @Composable ColumnScope.() -> Unit,
) {
    val colors = LearnmateTheme.colors
    val needsFamily =
        section in setOf(SettingsSection.Telegram, SettingsSection.PinAndPassword, SettingsSection.Mentor, SettingsSection.DeleteData)
    LearnmateCard(modifier.fillMaxWidth().testTag("settings-section-${section.name}")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (section == SettingsSection.PinAndPassword) "PIN and fallback password" else section.label,
                Modifier.weight(1f).semantics { heading() },
                color = colors.ink,
                style = MaterialTheme.typography.titleLarge,
            )
            action?.invoke()
        }
        if (needsFamily && state.loading) {
            Box(Modifier.fillMaxWidth().height(48.dp).background(colors.line, LearnmateShapes.button))
        } else {
            body()
            if (state.noticeSection == section) state.notice?.let { LearnmateAlert(it, AlertTone.Ok) }
            if (state.errorSection == section) state.error?.let { LearnmateAlert(it, AlertTone.Error) }
        }
    }
}

@Composable
private fun AppearanceBody(
    appearance: Appearance,
    onAppearance: (Appearance) -> Unit,
) {
    SegmentedControl(
        listOf("Light", "Dark", "Match device"),
        selectedIndex = appearance.ordinal,
        onSelect = { onAppearance(Appearance.entries[it]) },
    )
    Text(
        "You can also switch with the sun and moon button at the top of every screen.",
        color = LearnmateTheme.colors.inkSoft,
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
private fun TelegramBody(
    state: SettingsUiState,
    onSendTest: () -> Unit,
    onConnect: () -> Unit,
) {
    val colors = LearnmateTheme.colors
    val body = MaterialTheme.typography.bodyLarge
    val family = state.family
    when {
        family == null -> if (!state.loadFailed) Text(SETUP_FIRST, color = colors.inkSoft, style = body)
        family.telegramConnected -> {
            val handle = family.telegramHandle?.removePrefix("@")
            TelegramLine(if (handle.isNullOrBlank()) connectedLine(null) else "Connected: @$handle")
            SecondaryButton("Send a test message", onSendTest, Modifier.fillMaxWidth(), enabled = !state.busy)
        }
        else -> {
            Text("Grades, alerts and session PINs are sent to you in Telegram.", color = colors.inkSoft, style = body)
            if (state.linkCode == null) {
                SecondaryButton("Connect Telegram", onConnect, enabled = !state.busy)
            } else {
                Text("In Telegram, open the Learnmate bot and send this message:", color = colors.inkSoft, style = body)
                SelectionContainer {
                    Text(
                        "/start ${state.linkCode}",
                        Modifier.background(colors.blueTint, LearnmateShapes.button).padding(14.dp),
                        color = colors.blueText,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        style = body,
                    )
                }
                Text(
                    "Waiting for Telegram…",
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = colors.inkSoft,
                    style = MaterialTheme.typography.bodySmall,
                )
                GhostButton("Get a new code", onConnect, enabled = !state.busy)
            }
        }
    }
}

@Composable
private fun PinBody(
    state: SettingsUiState,
    onOpenChangePassword: () -> Unit,
) {
    val colors = LearnmateTheme.colors
    val family = state.family
    Text(
        "A new 4-digit PIN is made for every session and shown before you hand over. " +
            "You can make a new one there, or with New PIN in Telegram.",
        color = colors.inkSoft,
        style = MaterialTheme.typography.bodyLarge,
    )
    if (family == null) {
        if (!state.loadFailed) Text(SETUP_FIRST, color = colors.inkSoft, style = MaterialTheme.typography.bodyLarge)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Fallback password", color = colors.ink, style = MaterialTheme.typography.titleSmall)
            Text(fallbackSetLine(family.fallbackSetAt), color = colors.inkSoft, style = MaterialTheme.typography.bodySmall)
        }
        if (family.fallbackSet) LearnmateChip("Set", ChipTone.Ok) else LearnmateChip("Not set", ChipTone.Warn)
    }
    SecondaryButton("Change fallback password", onOpenChangePassword, enabled = family.fallbackSet && !state.busy)
}

@Composable
private fun MentorBody(
    state: SettingsUiState,
    onOutsideBooks: (Boolean) -> Unit,
) {
    val family = state.family
    val child = family?.childName ?: "Your child"
    LearnmateToggle(
        label = "Allow checking outside the books",
        checked = family?.outsideBooksAllowed ?: true,
        onCheckedChange = onOutsideBooks,
        supporting = "$child can pick \"Send and check outside the books\". Those answers are marked.",
        enabled = family != null && !state.busy,
    )
}

@Composable
private fun DeleteBody(
    state: SettingsUiState,
    onOpenDelete: () -> Unit,
) {
    Text(
        "Removes every subject, material, session, test and grade. Settings and Telegram stay.",
        color = LearnmateTheme.colors.inkSoft,
        style = MaterialTheme.typography.bodyLarge,
    )
    val family = state.family
    DangerButton(deleteTitle(family?.childName), onOpenDelete, enabled = family?.fallbackSet == true && !state.busy)
}

@Composable
private fun ColumnScope.ChangePasswordDialog(
    d: SettingsDialog.ChangePassword,
    busy: Boolean,
    actions: SettingsDialogActions,
) {
    val colors = LearnmateTheme.colors
    val first = passwordError(d.password, d.again)
    val again = againError(d.password, d.again)
    if (!d.useCode) {
        PasswordField(d.current, actions.onCurrent, "Current password", enabled = !busy)
        GhostButton("Forgot it? Send a code to Telegram", {
            actions.onUseCode(true)
            actions.onSendCode()
        })
    } else {
        if (d.codeSent) Text(CODE_SENT, color = colors.inkSoft, style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            d.code,
            { actions.onCode(it.filter(Char::isDigit).take(6)) },
            Modifier.fillMaxWidth(),
            label = { Text("Code from Telegram") },
            singleLine = true,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            shape = LearnmateShapes.input,
            colors = learnmateFieldColors(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GhostButton("Send a new code", actions.onSendCode)
            GhostButton("Use the current password instead", { actions.onUseCode(false) })
        }
    }
    PasswordField(
        d.password,
        actions.onPassword,
        "New password",
        isError = first != null,
        supporting = first ?: "At least 8 characters",
        enabled = !busy,
    )
    PasswordField(d.again, actions.onAgain, "Type it again", isError = again != null, supporting = again, enabled = !busy)
    d.error?.let { LearnmateAlert(it, AlertTone.Error) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        GhostButton("Cancel", actions.onDismiss)
        PrimaryButton("Change password", actions.onSubmitChange, enabled = d.canSubmit() && !busy)
    }
}

@Composable
private fun ColumnScope.DeleteDialog(
    d: SettingsDialog.DeleteData,
    busy: Boolean,
    actions: SettingsDialogActions,
) {
    Text(
        "This can't be undone. Type the fallback password to confirm.",
        color = LearnmateTheme.colors.inkSoft,
        style = MaterialTheme.typography.bodyLarge,
    )
    PasswordField(d.password, actions.onDeletePassword, "Fallback password", enabled = !busy)
    d.error?.let { LearnmateAlert(it, AlertTone.Error) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        GhostButton("Cancel", actions.onDismiss)
        DangerButton("Delete everything", actions.onSubmitDelete, enabled = d.password.isNotEmpty() && !busy)
    }
}

@Composable
fun SettingsRoute(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val resolver = LocalContext.current.contentResolver
    val authorizer = container.classroomAuthorizer
    // Saved when a picker opens: the activity may be recreated before the result comes back.
    var pendingSubject by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingLink by rememberSaveable { mutableStateOf<String?>(null) }
    val controller = remember { SettingsController(container.familyRepository, scope) }
    LaunchedEffect(controller) { controller.load() }
    val subjectsController = remember { SubjectsController(container.subjectRepository, container.materialRepository, scope) }
    LaunchedEffect(subjectsController) { subjectsController.load() }
    val subjects by subjectsController.state.collectAsState()
    // Saved so the dialog comes back when the activity is recreated while a picker or consent screen is open.
    var materialDialogFor by rememberSaveable { mutableStateOf<Long?>(null) }
    val addMaterialController =
        remember {
            AddMaterialController(
                container.subjectRepository,
                container.materialRepository,
                scope,
                onSubjectCreated = subjectsController::load,
                onClosed = { id ->
                    materialDialogFor = null
                    if (id != null) subjectsController.showSubject(id)
                },
            ).also { c -> materialDialogFor?.let { c.open(it, subjects.subjects) } }
        }
    LaunchedEffect(subjects.subjects) { addMaterialController.setSubjects(subjects.subjects) }
    val addMaterial by addMaterialController.state.collectAsState()
    val pickFiles =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            addMaterialController.upload(uris.map { resolver.uploadFile(it) }, pendingSubject)
        }
    val consent =
        rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
            val link = pendingLink ?: return@rememberLauncherForActivityResult
            val id = pendingSubject ?: return@rememberLauncherForActivityResult
            addMaterialController.onClassroomAuth(authorizer.fromConsent(res.resultCode, res.data), link, id)
        }
    val addMaterialActions =
        AddMaterialActions(
            onSubject = addMaterialController::selectSubject,
            onNewSubject = addMaterialController::startNewSubject,
            onNewSubjectName = addMaterialController::setNewSubjectName,
            onSaveNewSubject = addMaterialController::saveNewSubject,
            onCancelNewSubject = addMaterialController::cancelNewSubject,
            onChooseFiles = {
                pendingSubject = addMaterial.subjectId
                materialDialogFor = addMaterial.subjectId
                pickFiles.launch(arrayOf("image/*", "application/pdf", WORD_MIME))
            },
            onLink = addMaterialController::setLink,
            onSave = {
                val s = addMaterialController.state.value
                if (addMaterialController.save() == SaveStep.NeedsToken) {
                    val link = s.link.trim()
                    val id = s.subjectId!!
                    pendingLink = link
                    pendingSubject = id
                    materialDialogFor = id
                    scope.launch {
                        when (val r = authorizer.authorize()) {
                            is ClassroomAuthResult.NeedsConsent ->
                                try {
                                    consent.launch(r.request)
                                } catch (_: ActivityNotFoundException) {
                                    addMaterialController.onClassroomAuth(ClassroomAuthResult.Blocked, link, id)
                                }
                            else -> addMaterialController.onClassroomAuth(r, link, id)
                        }
                    }
                }
            },
            onDismiss = addMaterialController::dismiss,
        )
    val examsController = remember { ExamsController(container.examRepository, scope) }
    // Renamed or deleted subjects change exam rows, so reload on any change; this is also the first load.
    LaunchedEffect(examsController, subjects.subjects.map { it.id to it.name }) { examsController.load() }
    val exams by examsController.state.collectAsState()
    val examActions =
        ExamActions(
            onRetryLoad = examsController::load,
            onOpenAdd = examsController::openAdd,
            onOpenEdit = examsController::openEdit,
            onSubject = examsController::setSubject,
            onName = examsController::setName,
            onDate = examsController::setDate,
            onOpenRemove = examsController::openRemove,
            onCancelRemove = examsController::cancelRemove,
            onSubmit = examsController::submit,
            onDismiss = examsController::dismissDialog,
        )
    val subjectActions =
        SubjectActions(
            onToggle = subjectsController::toggle,
            onRetryLoad = subjectsController::load,
            onRetryMaterials = subjectsController::retryMaterials,
            onOpenAdd = subjectsController::openAdd,
            onAddMaterial = { id ->
                materialDialogFor = id
                addMaterialController.open(id, subjectsController.state.value.subjects)
            },
            onOpenRename = subjectsController::openRename,
            onOpenDeleteSubject = subjectsController::openDeleteSubject,
            onOpenDeleteMaterial = subjectsController::openDeleteMaterial,
            onName = subjectsController::setName,
            onSubmit = subjectsController::submit,
            onDismiss = subjectsController::dismissDialog,
        )
    val state by controller.state.collectAsState()
    val appearance by container.appearanceRepository.appearance.collectAsState(initial = null)
    val systemDark = isSystemInDarkTheme()
    val actions =
        SettingsDialogActions(
            onDismiss = controller::dismissDialog,
            onCurrent = controller::setCurrent,
            onPassword = controller::setNewPassword,
            onAgain = controller::setAgain,
            onCode = controller::setCode,
            onUseCode = controller::useCode,
            onSendCode = controller::sendCode,
            onSubmitChange = controller::submitChangePassword,
            onDeletePassword = controller::setDeletePassword,
            onSubmitDelete = controller::submitDelete,
        )
    SettingsScreen(
        state = state,
        appearance = appearance ?: Appearance.MatchDevice,
        dark = appearance?.isDark(systemDark) ?: systemDark,
        onDarkChange = { scope.launch { container.appearanceRepository.setAppearance(if (it) Appearance.Dark else Appearance.Light) } },
        onAppearance = { scope.launch { container.appearanceRepository.setAppearance(it) } },
        onBack = onBack,
        onRetryLoad = controller::load,
        onSendTest = controller::sendTestMessage,
        onConnectTelegram = controller::connectTelegram,
        onOutsideBooks = controller::setOutsideBooks,
        onOpenChangePassword = controller::openChangePassword,
        onOpenDelete = controller::openDeleteData,
        dialogActions = actions,
        subjects = subjects,
        subjectActions = subjectActions,
        exams = exams,
        examActions = examActions,
        addMaterial = addMaterial,
        addMaterialActions = addMaterialActions,
    )
}
