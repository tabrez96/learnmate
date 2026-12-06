package app.learnmate.ui.endsession

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import app.learnmate.AppContainer
import app.learnmate.data.settings.Appearance
import app.learnmate.domain.EndSummary
import app.learnmate.domain.MISSED_TEST_NOTE
import app.learnmate.domain.PinNotice
import app.learnmate.domain.endedChip
import app.learnmate.domain.gradeTile
import app.learnmate.domain.leftTile
import app.learnmate.domain.locksTile
import app.learnmate.domain.notice
import app.learnmate.domain.pointsTile
import app.learnmate.domain.recapLine
import app.learnmate.session.end.EndMode
import app.learnmate.session.end.EndSessionController
import app.learnmate.session.end.EndSessionUiState
import app.learnmate.session.end.canResend
import app.learnmate.session.end.fallbackLocked
import app.learnmate.session.end.fallbackNotice
import app.learnmate.session.mentor.elapsedMinutes
import app.learnmate.ui.components.AlertTone
import app.learnmate.ui.components.ChipTone
import app.learnmate.ui.components.GhostButton
import app.learnmate.ui.components.GradientHeroCard
import app.learnmate.ui.components.LearnmateAlert
import app.learnmate.ui.components.LearnmateCard
import app.learnmate.ui.components.LearnmateChip
import app.learnmate.ui.components.LearnmateTopBar
import app.learnmate.ui.components.PasswordField
import app.learnmate.ui.components.PinDots
import app.learnmate.ui.components.PinKeypad
import app.learnmate.ui.components.PrimaryButton
import app.learnmate.ui.components.SecondaryButton
import app.learnmate.ui.components.SessionPill
import app.learnmate.ui.components.StatTile
import app.learnmate.ui.components.TelegramLine
import app.learnmate.ui.components.ThemeSwitch
import app.learnmate.ui.theme.LearnmateShapes
import app.learnmate.ui.theme.LearnmateSpacing
import app.learnmate.ui.theme.LearnmateTheme
import app.learnmate.ui.theme.pageBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

@Composable
fun EndSessionScreen(
    state: EndSessionUiState,
    dark: Boolean,
    elapsedMinutes: Int,
    now: Instant,
    onDarkChange: (Boolean) -> Unit,
    onDigit: (Int) -> Unit,
    onDelete: () -> Unit,
    onResend: () -> Unit,
    onKeepStudying: () -> Unit,
    onOpenFallback: () -> Unit,
    onBackToPad: () -> Unit,
    onPassword: (String) -> Unit,
    onForceEnd: () -> Unit,
    onHome: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    Column(modifier.fillMaxSize().pageBackground(LearnmateTheme.colors.paper, LearnmateTheme.surfaces)) {
        LearnmateTopBar {
            ThemeSwitch(dark, onDarkChange)
            if (state.mode == EndMode.Ended) GhostButton("Settings", onSettings) else SessionPill(elapsedMinutes)
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val ended = state.mode == EndMode.Ended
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
                verticalAlignment = if (ended) Alignment.Top else Alignment.CenterVertically,
            ) {
                when (state.mode) {
                    EndMode.Pin -> {
                        PinLeft(state, elapsedMinutes, now, onKeepStudying, Modifier.weight(1f))
                        PinRight(state, now, onDigit, onDelete, onResend, onOpenFallback, Modifier.weight(1f))
                    }
                    EndMode.Fallback -> {
                        FallbackLeft(onBackToPad, Modifier.weight(1f))
                        FallbackRight(state, now, onPassword, onForceEnd, Modifier.weight(1f))
                    }
                    EndMode.Ended ->
                        state.summary?.let {
                            EndedLeft(state.childName, it, zone, Modifier.weight(1f))
                            EndedRight(it, zone, onHome, Modifier.weight(1f))
                        }
                }
            }
        }
    }
}

@Composable
private fun Headline(text: String) {
    Text(text, color = LearnmateTheme.colors.ink, style = MaterialTheme.typography.headlineLarge)
}

@Composable
private fun PinLeft(
    state: EndSessionUiState,
    elapsedMinutes: Int,
    now: Instant,
    onKeepStudying: () -> Unit,
    modifier: Modifier,
) {
    val colors = LearnmateTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Headline("Parent: enter the session PIN to end the session")
        Text(recapLine(state.childName, elapsedMinutes), color = colors.inkSoft, style = MaterialTheme.typography.bodyLarge)
        if (state.testMissed) LearnmateAlert(MISSED_TEST_NOTE, AlertTone.Warning)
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
        SecondaryButton("Keep studying", onKeepStudying, enabled = !state.busy)
    }
}

@Composable
private fun PinRight(
    state: EndSessionUiState,
    now: Instant,
    onDigit: (Int) -> Unit,
    onDelete: () -> Unit,
    onResend: () -> Unit,
    onOpenFallback: () -> Unit,
    modifier: Modifier,
) {
    val padFocus = remember { FocusRequester() }
    LaunchedEffect(state.mode) { if (state.mode == EndMode.Pin) padFocus.requestFocus() }
    val locked = state.pad.isLocked(now)
    // The card is the focus target so a physical keyboard types into the pad without tapping first.
    Box(
        modifier
            .testTag("pinPad")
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
                PinDots(filled = state.pad.digits.length, error = state.pad.showWrong)
                PinKeypad(onDigit, onDelete, Modifier.alpha(if (locked) 0.4f else 1f), enabled = !locked)
                GhostButton("Forgot the PIN? Send it to Telegram", onResend, enabled = state.canResend(now) && !state.busy)
                if (state.pad.fallbackAvailable) GhostButton("PIN not working? Use the fallback password", onOpenFallback)
            }
        }
    }
}

private fun digitOf(key: Key): Int? =
    when (key) {
        Key.Zero, Key.NumPad0 -> 0
        Key.One, Key.NumPad1 -> 1
        Key.Two, Key.NumPad2 -> 2
        Key.Three, Key.NumPad3 -> 3
        Key.Four, Key.NumPad4 -> 4
        Key.Five, Key.NumPad5 -> 5
        Key.Six, Key.NumPad6 -> 6
        Key.Seven, Key.NumPad7 -> 7
        Key.Eight, Key.NumPad8 -> 8
        Key.Nine, Key.NumPad9 -> 9
        else -> null
    }

@Composable
private fun FallbackLeft(
    onBackToPad: () -> Unit,
    modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Headline("Force end the session")
        Text(
            "Use this only when the session PIN isn't working. It's the fallback password you chose when you set up Learnmate.",
            color = LearnmateTheme.colors.inkSoft,
            style = MaterialTheme.typography.bodyLarge,
        )
        LearnmateAlert("Telegram will be told: the session was force-ended with the fallback password.", AlertTone.Warning)
        SecondaryButton("Back to the PIN pad", onBackToPad)
    }
}

@Composable
private fun FallbackRight(
    state: EndSessionUiState,
    now: Instant,
    onPassword: (String) -> Unit,
    onForceEnd: () -> Unit,
    modifier: Modifier,
) {
    val passwordFocus = remember { FocusRequester() }
    LaunchedEffect(state.mode) { if (state.mode == EndMode.Fallback) passwordFocus.requestFocus() }
    val colors = LearnmateTheme.colors
    LearnmateCard(modifier) {
        Text("Fallback password", color = colors.ink, style = MaterialTheme.typography.titleLarge)
        PasswordField(
            value = state.password,
            onValueChange = onPassword,
            label = "Fallback password",
            modifier = Modifier.focusRequester(passwordFocus).testTag("fallbackPassword"),
            imeAction = ImeAction.Done,
            keyboardActions = KeyboardActions(onDone = { onForceEnd() }),
        )
        state.fallbackNotice(now)?.let { LearnmateAlert(it, AlertTone.Error) }
        state.error?.let { LearnmateAlert(it, AlertTone.Error) }
        PrimaryButton(
            "Force end session",
            onForceEnd,
            Modifier.fillMaxWidth(),
            enabled = state.password.isNotEmpty() && !state.busy && !state.fallbackLocked(now),
        )
        Text(
            "3 wrong tries lock the fallback password for 1 hour. Forgot it too? Change it in Settings once the session is over.",
            color = colors.inkSoft,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun EndedLeft(
    childName: String,
    summary: EndSummary,
    zone: ZoneId,
    modifier: Modifier,
) {
    val tiles =
        listOfNotNull(
            "${summary.studiedMin} min" to "Studied",
            gradeTile(summary.grade) to "Daily test",
            pointsTile(summary.points) to "Points",
            leftTile(summary.leftCount) to "Left Learnmate",
            locksTile(summary.lockMinutes)?.let { it to "Inactivity locks" },
        )
    GradientHeroCard(modifier) {
        LearnmateChip(endedChip(summary.endedAt, zone), ChipTone.OnHero)
        Text(
            if (childName.isBlank()) "Well done!" else "Well done, $childName!",
            color = Color.White,
            style = MaterialTheme.typography.headlineLarge,
        )
        Text("Here's what happened today.", color = Color.White.copy(alpha = 0.92f), style = MaterialTheme.typography.bodyLarge)
        tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (value, label) -> StatTile(value, label, Modifier.weight(1f)) }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun EndedRight(
    summary: EndSummary,
    zone: ZoneId,
    onHome: () -> Unit,
    modifier: Modifier,
) {
    val colors = LearnmateTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        LearnmateCard(Modifier.fillMaxWidth()) {
            Text("Timeline", color = colors.ink, style = MaterialTheme.typography.titleLarge)
            summary.timeline.forEach { entry ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(colors.card, LearnmateShapes.button)
                        .border(1.dp, colors.line, LearnmateShapes.button)
                        .padding(horizontal = 14.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(entry.time, color = colors.inkSoft, style = MaterialTheme.typography.bodySmall)
                    Text(entry.label, color = colors.ink, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        TelegramLine(
            if (summary.synced) {
                "Summary sent to Telegram."
            } else {
                "Ended without a connection. The summary goes to Telegram when the server is back."
            },
        )
        PrimaryButton("Back to home", onHome, Modifier.fillMaxWidth())
    }
}

@Composable
fun EndSessionRoute(
    container: AppContainer,
    testMissed: Boolean,
    onKeepStudying: () -> Unit,
    onHome: () -> Unit,
    onSettings: () -> Unit,
) {
    val session by container.sessionRepository.current.collectAsState(initial = null)
    val current = session ?: return
    val scope = rememberCoroutineScope()
    val controller =
        remember(current.id) {
            EndSessionController(
                current.id,
                testMissed,
                container.sessionRepository,
                container.offlineEndRepository,
                { container.sessionRepository.current.first() },
                { container.familyRepository.get()?.childName },
                scope,
                attempts = container.endAttemptStore,
            )
        }
    LaunchedEffect(controller) { controller.load() }
    val state by controller.state.collectAsState()
    val appearance by container.appearanceRepository.appearance.collectAsState(initial = null)
    val systemDark = isSystemInDarkTheme()
    // One-second ticker for the lockout countdowns and the resend timer.
    val now by produceState(Instant.now()) {
        while (true) {
            delay(1_000)
            value = Instant.now()
        }
    }
    EndSessionScreen(
        state = state,
        dark = appearance?.isDark(systemDark) ?: systemDark,
        elapsedMinutes = elapsedMinutes(current.startedAt, now.toEpochMilli()),
        now = now,
        onDarkChange = { scope.launch { container.appearanceRepository.setAppearance(if (it) Appearance.Dark else Appearance.Light) } },
        onDigit = controller::type,
        onDelete = controller::delete,
        onResend = controller::resend,
        onKeepStudying = onKeepStudying,
        onOpenFallback = controller::openFallback,
        onBackToPad = controller::backToPad,
        onPassword = controller::password,
        onForceEnd = controller::forceEnd,
        onHome = onHome,
        onSettings = onSettings,
    )
}
