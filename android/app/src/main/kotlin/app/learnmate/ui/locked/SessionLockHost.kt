package app.learnmate.ui.locked

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.learnmate.AppContainer
import app.learnmate.data.api.ApiError
import app.learnmate.data.settings.Appearance
import app.learnmate.domain.PinNotice
import app.learnmate.domain.notice
import app.learnmate.session.InactivityMonitor
import app.learnmate.session.InactivityPhase
import app.learnmate.session.InactivityTimer
import app.learnmate.session.locked.UnlockController
import app.learnmate.session.locked.UnlockUiState
import app.learnmate.session.locked.WARNING_SECONDS
import app.learnmate.session.locked.canResend
import app.learnmate.session.locked.countdownText
import app.learnmate.session.locked.lockedReason
import app.learnmate.session.locked.lockedTelegramLine
import app.learnmate.session.locked.pickUpLine
import app.learnmate.session.locked.warningBody
import app.learnmate.session.locked.warningTitle
import app.learnmate.session.mentor.elapsedMinutes
import app.learnmate.ui.components.AlertTone
import app.learnmate.ui.components.ChipTone
import app.learnmate.ui.components.GhostButton
import app.learnmate.ui.components.LearnmateAlert
import app.learnmate.ui.components.LearnmateCard
import app.learnmate.ui.components.LearnmateChip
import app.learnmate.ui.components.LearnmateDialogHost
import app.learnmate.ui.components.LearnmateTopBar
import app.learnmate.ui.components.LockGlyph
import app.learnmate.ui.components.PinDots
import app.learnmate.ui.components.PinKeypad
import app.learnmate.ui.components.PrimaryButton
import app.learnmate.ui.components.SessionPill
import app.learnmate.ui.components.TelegramLine
import app.learnmate.ui.components.ThemeSwitch
import app.learnmate.ui.components.digitOf
import app.learnmate.ui.theme.LearnmateShapes
import app.learnmate.ui.theme.LearnmateSpacing
import app.learnmate.ui.theme.LearnmateTheme
import app.learnmate.ui.theme.pageBackground
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private const val WARN_AFTER_MS = 240_000L
private const val LOCK_AFTER_MS = 300_000L

/** Under reduced motion the ring jumps to each new value instead of sweeping. */
fun ringAnimationSpec(reduceMotion: Boolean): AnimationSpec<Float> = if (reduceMotion) snap() else tween(1_000, easing = LinearEasing)

fun Context.reduceMotion(): Boolean = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

@Composable
fun CountdownRing(
    seconds: Int,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LearnmateTheme.colors
    val sweep by animateFloatAsState(360f * seconds / WARNING_SECONDS, ringAnimationSpec(reduceMotion), label = "ring")
    // The number is not announced: the dialog's body text says the time once, when it opens.
    Box(modifier.size(132.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            val inset = Offset(stroke / 2, stroke / 2)
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(colors.line, 0f, 360f, false, inset, arcSize, style = Stroke(stroke))
            drawArc(colors.blue, -90f, sweep, false, inset, arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
        }
        Text(countdownText(seconds), color = colors.ink, style = MaterialTheme.typography.headlineLarge)
    }
}

/** The content of the "Still there?" dialog. */
@Composable
fun ColumnScope.InactivityWarning(
    seconds: Int,
    reduceMotion: Boolean,
    onKeepGoing: () -> Unit,
) {
    val colors = LearnmateTheme.colors
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // After the dialog host has dropped the focus of the screen behind it.
        awaitFrame()
        focus.requestFocus()
    }
    // Announced once: the spoken text is frozen at the value it had when the dialog opened.
    val announced = remember { warningBody(seconds) }
    CountdownRing(seconds, reduceMotion, Modifier.align(Alignment.CenterHorizontally))
    Text(
        warningBody(seconds),
        Modifier.clearAndSetSemantics { contentDescription = announced },
        color = colors.inkSoft,
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
    )
    PrimaryButton("I'm here, keep going", onKeepGoing, Modifier.fillMaxWidth().focusRequester(focus).testTag("keepGoing"))
    Text(
        "Tapping anywhere keeps the session going too.",
        Modifier.fillMaxWidth(),
        color = colors.inkSoft,
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
    )
}

@Composable
fun SessionLockedScreen(
    state: UnlockUiState,
    name: String,
    lockedTime: String,
    pausedStep: String?,
    elapsedMinutes: Int,
    dark: Boolean,
    now: Instant,
    onDarkChange: (Boolean) -> Unit,
    onDigit: (Int) -> Unit,
    onDelete: () -> Unit,
    onResend: () -> Unit,
    onOpenFallback: () -> Unit,
    onEndInstead: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .pageBackground(LearnmateTheme.colors.paper, LearnmateTheme.surfaces)
            // Nothing reaches the screen underneath.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Final).changes.forEach { it.consume() }
                }
            },
    ) {
        LearnmateTopBar {
            ThemeSwitch(dark, onDarkChange)
            SessionPill(elapsedMinutes, locked = true)
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(
                        vertical = LearnmateSpacing.screenPaddingVertical - 4.dp,
                        horizontal = LearnmateSpacing.screenPaddingHorizontal,
                    ),
                horizontalArrangement = Arrangement.spacedBy(LearnmateSpacing.blockGapLarge),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LockedLeft(state, name, lockedTime, pausedStep, now, Modifier.weight(1f))
                LockedRight(state, now, onDigit, onDelete, onResend, onOpenFallback, onEndInstead, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun LockedLeft(
    state: UnlockUiState,
    name: String,
    lockedTime: String,
    pausedStep: String?,
    now: Instant,
    modifier: Modifier,
) {
    val colors = LearnmateTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            Modifier.size(72.dp).background(LearnmateTheme.gradients.brand, LearnmateShapes.tile),
            contentAlignment = Alignment.Center,
        ) { LockGlyph(Color.White, size = 32.dp) }
        Text("Session locked", color = colors.ink, style = MaterialTheme.typography.headlineLarge)
        Text(lockedReason(lockedTime), color = colors.inkSoft, style = MaterialTheme.typography.bodyLarge)
        LearnmateCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LearnmateChip("Paused", ChipTone.Blue)
                Text(
                    pausedStep ?: "Today's session",
                    color = colors.ink,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
            }
            Text(pickUpLine(name), color = colors.inkSoft, style = MaterialTheme.typography.bodySmall)
        }
        TelegramLine(lockedTelegramLine(name, lockedTime))
        when (val notice = state.pad.notice(now)) {
            PinNotice.None -> {}
            is PinNotice.Wrong -> LearnmateAlert(notice.text, AlertTone.Error)
            is PinNotice.Locked -> LearnmateAlert(notice.text, AlertTone.Error, title = notice.title)
        }
        if (state.pinSent) {
            LearnmateAlert(
                "The session PIN was sent to your Telegram again. It's the same PIN as when the session started.",
                AlertTone.Info,
            )
        }
        state.error?.let { LearnmateAlert(it, AlertTone.Error) }
    }
}

@Composable
private fun LockedRight(
    state: UnlockUiState,
    now: Instant,
    onDigit: (Int) -> Unit,
    onDelete: () -> Unit,
    onResend: () -> Unit,
    onOpenFallback: () -> Unit,
    onEndInstead: () -> Unit,
    modifier: Modifier,
) {
    val padFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { padFocus.requestFocus() }
    val locked = state.pad.isLocked(now)
    // The card is the focus target so a physical keyboard types into the pad without tapping first.
    Box(
        modifier
            .testTag("unlockPad")
            .focusRequester(padFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val digit = digitOf(event.key)
                when {
                    digit != null -> onDigit(digit).let { true }
                    event.key == Key.Backspace || event.key == Key.Delete -> onDelete().let { true }
                    else -> false
                }
            },
    ) {
        LearnmateCard(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    "Parent: enter the session PIN to continue",
                    color = LearnmateTheme.colors.ink,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                PinDots(filled = state.pad.digits.length, error = state.pad.showWrong)
                PinKeypad(onDigit, onDelete, Modifier.alpha(if (locked) 0.4f else 1f), enabled = !locked)
                GhostButton("Forgot the PIN? Send it to Telegram", onResend, enabled = state.canResend(now) && !state.busy)
                if (state.pad.fallbackAvailable) {
                    GhostButton(
                        "PIN not working? Use the fallback password",
                        onOpenFallback,
                        enabled = !state.busy,
                    )
                }
                GhostButton("End the session instead", onEndInstead, enabled = !state.busy)
            }
        }
    }
}

/**
 * Draws the warning dialog or the locked screen over [content]. [content] is composed at one call site, so it is never
 * recreated: after an unlock the screen underneath is exactly as it was.
 */
@Composable
fun SessionLockHost(
    phase: InactivityPhase,
    warning: @Composable ColumnScope.() -> Unit,
    warningTitle: String,
    onKeepGoing: () -> Unit,
    locked: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    // So typed keys can't reach a text field underneath.
    LaunchedEffect(phase) { if (phase == InactivityPhase.Locked) focusManager.clearFocus(force = true) }
    Box(Modifier.fillMaxSize()) {
        LearnmateDialogHost(
            title = if (phase == InactivityPhase.Warning) warningTitle else null,
            onDismiss = onKeepGoing,
            content = {
                Box(Modifier.fillMaxSize().then(if (phase == InactivityPhase.Locked) lockedContent else Modifier)) {
                    content()
                }
            },
            centerTitle = true,
            dialog = warning,
        )
        if (phase == InactivityPhase.Locked) locked()
    }
    BackHandler(enabled = phase == InactivityPhase.Locked) {}
}

/** Hidden from accessibility and closed to keyboard focus (Tab) while locked; the content stays composed. */
@OptIn(ExperimentalComposeUiApi::class)
private val lockedContent =
    Modifier
        .clearAndSetSemantics {}
        .focusProperties { enter = { FocusRequester.Cancel } }
        .focusGroup()

private val TimeFormat = DateTimeFormatter.ofPattern("HH:mm")

/** Wires the inactivity monitor, the warning and the locked screen around [content] (the NavHost). */
@Composable
fun SessionLockRoute(
    container: AppContainer,
    enabled: Boolean,
    onEndInstead: () -> Unit,
    onOpenFallback: () -> Unit,
    content: @Composable () -> Unit,
) {
    val session by container.sessionRepository.current.collectAsState(initial = null)
    val sessionId = session?.id
    val scope = rememberCoroutineScope()
    // Built whether or not the lock is enabled, so going to S08 and back keeps a latched lock.
    val monitor =
        remember(sessionId) {
            sessionId?.let { sid ->
                InactivityMonitor(
                    InactivityTimer(WARN_AFTER_MS, LOCK_AFTER_MS, SystemClock.elapsedRealtime()),
                    SystemClock::elapsedRealtime,
                    { container.presenceRepository.record(sid, it) },
                )
            }
        }
    LaunchedEffect(monitor) { monitor?.start(this, container.userActivity) }
    val writing by container.mentorWriting.collectAsState()
    LaunchedEffect(monitor, enabled, writing) { if (!enabled || writing) monitor?.pause() else monitor?.resume() }
    val monitorPhase = monitor?.phase?.collectAsState()?.value ?: InactivityPhase.Active
    val phase = if (enabled) monitorPhase else InactivityPhase.Active
    val isLocked = phase == InactivityPhase.Locked

    val seconds by produceState(WARNING_SECONDS, monitor, phase == InactivityPhase.Warning) {
        if (phase != InactivityPhase.Warning) value = WARNING_SECONDS
        while (phase == InactivityPhase.Warning) {
            value = monitor?.secondsToLock() ?: WARNING_SECONDS
            delay(1_000)
        }
    }
    val name by produceState("") {
        value =
            try {
                container.familyRepository.get()?.childName ?: ""
            } catch (_: ApiError) {
                ""
            }
    }
    val lockedTime =
        remember(isLocked) {
            val at = monitor?.lockedAtMs()
            val instant = at?.let { Instant.now().minusMillis(SystemClock.elapsedRealtime() - it) } ?: Instant.now()
            TimeFormat.format(instant.atZone(ZoneId.systemDefault()))
        }
    val controller =
        remember(sessionId) {
            sessionId?.let {
                UnlockController(
                    it,
                    container.presenceRepository,
                    container.sessionRepository,
                    container.offlineEndRepository,
                    scope,
                    onUnlocked = { monitor?.unlock() },
                    attempts = container.endAttemptStore,
                )
            }
        }
    // Fresh counts shared with S08 each time the lock opens, including after returning from S08.
    LaunchedEffect(controller, isLocked) { if (isLocked) controller?.load() }
    val unlockState by (controller?.state ?: remember { MutableStateFlow(UnlockUiState()) }).collectAsState()
    val pausedStep by container.pausedStep.collectAsState()

    val appearance by container.appearanceRepository.appearance.collectAsState(initial = null)
    val systemDark = isSystemInDarkTheme()
    val dark = appearance?.isDark(systemDark) ?: systemDark
    val now by produceState(Instant.now()) {
        while (true) {
            delay(1_000)
            value = Instant.now()
        }
    }
    val reduceMotion = LocalContext.current.reduceMotion()
    SessionLockHost(
        phase = phase,
        warning = { InactivityWarning(seconds, reduceMotion) { container.userActivity.tryEmit(Unit) } },
        warningTitle = warningTitle(name),
        onKeepGoing = { container.userActivity.tryEmit(Unit) },
        locked = {
            SessionLockedScreen(
                state = unlockState,
                name = name,
                lockedTime = lockedTime,
                pausedStep = pausedStep,
                elapsedMinutes = session?.let { elapsedMinutes(it.startedAt, now.toEpochMilli()) } ?: 0,
                dark = dark,
                now = now,
                onDarkChange = {
                    scope.launch {
                        container.appearanceRepository.setAppearance(
                            if (it) Appearance.Dark else Appearance.Light,
                        )
                    }
                },
                onDigit = { controller?.type(it) },
                onDelete = { controller?.delete() },
                onResend = { controller?.resend() },
                onOpenFallback = onOpenFallback,
                onEndInstead = onEndInstead,
            )
        },
        content = content,
    )
}
