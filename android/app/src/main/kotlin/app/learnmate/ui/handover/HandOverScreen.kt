package app.learnmate.ui.handover

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.learnmate.AppContainer
import app.learnmate.data.settings.Appearance
import app.learnmate.domain.StepState
import app.learnmate.ui.components.AlertTone
import app.learnmate.ui.components.ChipTone
import app.learnmate.ui.components.GhostButton
import app.learnmate.ui.components.GradientHeroCard
import app.learnmate.ui.components.LearnmateAlert
import app.learnmate.ui.components.LearnmateCard
import app.learnmate.ui.components.LearnmateChip
import app.learnmate.ui.components.LearnmateDialogHost
import app.learnmate.ui.components.LearnmateTopBar
import app.learnmate.ui.components.PrimaryButton
import app.learnmate.ui.components.StepRow
import app.learnmate.ui.components.TelegramLine
import app.learnmate.ui.components.ThemeSwitch
import app.learnmate.ui.theme.LearnmateShapes
import app.learnmate.ui.theme.LearnmateSpacing
import app.learnmate.ui.theme.LearnmateTheme
import app.learnmate.ui.theme.pageBackground
import kotlinx.coroutines.launch

@Composable
fun HandOverScreen(
    state: HandOverUiState,
    dark: Boolean,
    onDarkChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    onToggleHidden: () -> Unit,
    onAskNewPin: () -> Unit,
    onDismissNewPin: () -> Unit,
    onConfirmNewPin: () -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LearnmateTheme.colors
    LearnmateDialogHost(
        title = if (state.confirmOpen) CONFIRM_TITLE else null,
        onDismiss = onDismissNewPin,
        content = {
            Column(modifier.fillMaxSize().pageBackground(colors.paper, LearnmateTheme.surfaces)) {
                LearnmateTopBar(leading = {
                    GhostButton("← Back", onBack)
                    Text("Hand over", color = colors.ink, style = MaterialTheme.typography.titleMedium)
                }) {
                    ThemeSwitch(dark, onDarkChange)
                }
                Row(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = LearnmateSpacing.screenPaddingVertical, horizontal = LearnmateSpacing.screenPaddingHorizontal),
                    horizontalArrangement = Arrangement.spacedBy(LearnmateSpacing.blockGap),
                ) {
                    SummaryCard(state, onBack, Modifier.weight(1f))
                    PinColumn(state, onToggleHidden, onAskNewPin, onStart, Modifier.weight(1f))
                }
            }
        },
    ) {
        Text(CONFIRM_BODY, color = colors.inkSoft, style = MaterialTheme.typography.bodyLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
            GhostButton("Cancel", onDismissNewPin)
            PrimaryButton("Make a new PIN", onConfirmNewPin)
        }
    }
}

@Composable
private fun SummaryCard(
    state: HandOverUiState,
    onChange: () -> Unit,
    modifier: Modifier,
) {
    LearnmateCard(modifier) {
        Text(
            "Ready for today's session",
            Modifier.semantics { heading() },
            color = LearnmateTheme.colors.ink,
            style = MaterialTheme.typography.headlineLarge,
        )
        state.summary.forEachIndexed { i, item ->
            StepRow(
                i + 1,
                item.title,
                item.subtitle,
                StepState.Upcoming,
                trailing = if (i == 0) ({ GhostButton("Change", onChange) }) else null,
            )
        }
    }
}

@Composable
private fun PinColumn(
    state: HandOverUiState,
    onToggleHidden: () -> Unit,
    onAskNewPin: () -> Unit,
    onStart: () -> Unit,
    modifier: Modifier,
) {
    val busy = state.makingPin || state.starting
    Column(modifier, verticalArrangement = Arrangement.spacedBy(LearnmateSpacing.blockGap)) {
        GradientHeroCard(Modifier.fillMaxWidth()) {
            state.pinMadeAt?.let { LearnmateChip(pinChipText(it), ChipTone.OnHero) }
            Text("Note the PIN for this session", color = Color.White, style = MaterialTheme.typography.titleLarge)
            Text(
                "You need it to end the session or unlock it. It works for this session only.",
                color = Color.White.copy(alpha = 0.9f),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (state.newPinMade) LearnmateAlert(state.newPinText(), AlertTone.Ok, title = NEW_PIN_TITLE)
            state.pinError?.let { LearnmateAlert(it, AlertTone.Error) }
            HeroPinDigits(state.pin, state.hidden)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                HeroTextButton("Make a new PIN", onAskNewPin, enabled = !busy, outlined = true)
                HeroTextButton(if (state.hidden) "Show PIN" else "Hide PIN", onToggleHidden, enabled = true, outlined = false)
            }
        }
        PrimaryButton(
            if (state.starting) "Starting…" else "Start session and hand over",
            onStart,
            Modifier.fillMaxWidth(),
            enabled = !busy,
        )
        state.startError?.let { LearnmateAlert(it, AlertTone.Error) }
        if (state.telegramConnected == false) {
            LearnmateAlert(TELEGRAM_WARNING, AlertTone.Warning)
        } else {
            TelegramLine(state.telegramLine())
        }
    }
}

@Composable
private fun HeroPinDigits(
    pin: String,
    hidden: Boolean,
) {
    Row(
        Modifier.clearAndSetSemantics {
            contentDescription = if (hidden) "Session PIN hidden" else "Session PIN " + pin.toList().joinToString(" ")
        },
        horizontalArrangement = Arrangement.spacedBy(if (pin.length > 6) 6.dp else 12.dp),
    ) {
        pin.forEach { digit ->
            // Tiles shrink to share the row, so a PIN of up to 12 digits stays readable; four digits get the full 76dp.
            Box(
                Modifier
                    .weight(1f, fill = false)
                    .widthIn(max = 76.dp)
                    .aspectRatio(76f / 92f)
                    .testTag("pinDigit")
                    .background(Color.White.copy(alpha = 0.16f), LearnmateShapes.tile)
                    .border(1.5.dp, Color.White.copy(alpha = 0.45f), LearnmateShapes.tile),
                contentAlignment = Alignment.Center,
            ) {
                if (hidden) {
                    Box(Modifier.size(14.dp).background(Color.White, CircleShape))
                } else {
                    Text(
                        digit.toString(),
                        color = Color.White,
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
    }
}

/** White-on-gradient button for the hero card; outlined for the main action, plain text for the quiet one. */
@Composable
private fun HeroTextButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean,
    outlined: Boolean,
) {
    val shape = LearnmateShapes.button
    Box(
        Modifier
            .defaultMinSize(minHeight = LearnmateSpacing.buttonMinHeight)
            .alpha(if (enabled) 1f else 0.4f)
            .then(if (outlined) Modifier.border(1.5.dp, Color.White.copy(alpha = 0.7f), shape) else Modifier)
            .clip(shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun HandOverRoute(
    container: AppContainer,
    onBack: () -> Unit,
    onStarted: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // Only the Show/Hide choice survives recreation, never the PIN itself.
    var hidden by rememberSaveable { mutableStateOf(false) }
    val controller =
        remember {
            HandOverController(
                container.handOverDrafts,
                container.sessionRepository,
                container.familyRepository,
                scope,
                initialHidden = hidden,
                onHiddenChange = { hidden = it },
            )
        }
    LaunchedEffect(controller) { controller.load() }
    val state by controller.state.collectAsState()
    val appearance by container.appearanceRepository.appearance.collectAsState(initial = null)
    val systemDark = isSystemInDarkTheme()
    // The draft (and with it the PIN) is dropped on every way out except Start; while Start runs there is no way out.
    val leave = { controller.leave(onBack) }
    BackHandler(enabled = true) { leave() }
    LaunchedEffect(state.missing) { if (state.missing) onBack() }
    HandOverScreen(
        state = state,
        dark = appearance?.isDark(systemDark) ?: systemDark,
        onDarkChange = { scope.launch { container.appearanceRepository.setAppearance(if (it) Appearance.Dark else Appearance.Light) } },
        onBack = leave,
        onToggleHidden = controller::toggleHidden,
        onAskNewPin = controller::askNewPin,
        onDismissNewPin = controller::dismissNewPin,
        onConfirmNewPin = controller::confirmNewPin,
        onStart = { controller.start(onStarted) },
    )
}
