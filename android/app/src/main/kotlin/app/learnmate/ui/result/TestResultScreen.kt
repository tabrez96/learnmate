package app.learnmate.ui.result

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnmate.AppContainer
import app.learnmate.data.api.TestDto
import app.learnmate.data.api.TestQuestionDto
import app.learnmate.data.api.TestResultDto
import app.learnmate.data.settings.Appearance
import app.learnmate.domain.TELEGRAM_PENDING
import app.learnmate.domain.TELEGRAM_RETRYING
import app.learnmate.domain.TELEGRAM_SAVED
import app.learnmate.domain.TELEGRAM_SENT
import app.learnmate.domain.badgeCard
import app.learnmate.domain.bandLine
import app.learnmate.domain.bonusLine
import app.learnmate.domain.greeting
import app.learnmate.domain.levelTile
import app.learnmate.domain.pointsTile
import app.learnmate.domain.resultChip
import app.learnmate.domain.rightAnswerLine
import app.learnmate.domain.scoreLabel
import app.learnmate.domain.testSourceLine
import app.learnmate.session.mentor.elapsedMinutes
import app.learnmate.session.result.TestResultController
import app.learnmate.session.result.TestResultUiState
import app.learnmate.ui.components.AlertTone
import app.learnmate.ui.components.ChipTone
import app.learnmate.ui.components.LearnmateAlert
import app.learnmate.ui.components.LearnmateCard
import app.learnmate.ui.components.LearnmateChip
import app.learnmate.ui.components.LearnmateTopBar
import app.learnmate.ui.components.PrimaryButton
import app.learnmate.ui.components.SecondaryButton
import app.learnmate.ui.components.SessionPill
import app.learnmate.ui.components.TelegramLine
import app.learnmate.ui.components.ThemeSwitch
import app.learnmate.ui.locked.reduceMotion
import app.learnmate.ui.theme.LearnmateShapes
import app.learnmate.ui.theme.LearnmateSpacing
import app.learnmate.ui.theme.LearnmateTheme
import app.learnmate.ui.theme.cardSurface
import app.learnmate.ui.theme.pageBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val CELEBRATION_MILLIS = 900

/** The design stacks the two columns below this width. */
private val NARROW = 720.dp

/** The count-up and the card pop. Reduced motion (animator duration scale 0) jumps straight to the end. */
fun celebrationSpec(reduceMotion: Boolean): AnimationSpec<Float> =
    if (reduceMotion) snap() else tween(CELEBRATION_MILLIS, easing = FastOutSlowInEasing)

@Composable
fun TestResultScreen(
    state: TestResultUiState,
    dark: Boolean,
    elapsedMinutes: Int,
    reduceMotion: Boolean,
    onDarkChange: (Boolean) -> Unit,
    onFinish: () -> Unit,
    onBonus: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val result = state.result
    Column(modifier.fillMaxSize().pageBackground(LearnmateTheme.colors.paper, LearnmateTheme.surfaces)) {
        LearnmateTopBar {
            ThemeSwitch(dark, onDarkChange)
            SessionPill(elapsedMinutes)
        }
        when {
            state.test == null && state.loading ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            state.test == null || result == null ->
                Column(
                    Modifier.fillMaxSize().padding(LearnmateSpacing.screenPaddingHorizontal),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    state.error?.let { LearnmateAlert(it, AlertTone.Error) }
                    SecondaryButton("Try again", onRetry)
                    PrimaryButton("Finish: ask a parent to end", onFinish)
                }
            else -> Body(state, state.test, result, reduceMotion, onFinish, onBonus)
        }
    }
}

@Composable
private fun Body(
    state: TestResultUiState,
    test: TestDto,
    result: TestResultDto,
    reduceMotion: Boolean,
    onFinish: () -> Unit,
    onBonus: () -> Unit,
) {
    val summary: @Composable (Modifier) -> Unit = { SummaryCard(state, test, result, reduceMotion, it) }
    val details: @Composable (Modifier) -> Unit = { Details(state, result, onFinish, onBonus, it) }
    BoxWithConstraints(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val padding = PaddingValues(LearnmateSpacing.screenPaddingHorizontal, LearnmateSpacing.screenPaddingVertical)
        if (maxWidth < NARROW) {
            Column(Modifier.fillMaxWidth().padding(padding), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                summary(Modifier.fillMaxWidth())
                details(Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(padding), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                summary(Modifier.weight(1f))
                details(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SummaryCard(
    state: TestResultUiState,
    test: TestDto,
    result: TestResultDto,
    reduceMotion: Boolean,
    modifier: Modifier,
) {
    val colors = LearnmateTheme.colors
    val spec = celebrationSpec(reduceMotion)
    // Reduced motion starts at the end values, so the first frame is already the final one.
    val count = remember(result.scorePct, reduceMotion) { Animatable(if (reduceMotion) result.scorePct.toFloat() else 0f) }
    val pop = remember(reduceMotion) { Animatable(if (reduceMotion) 1f else 0.9f) }
    LaunchedEffect(count) { if (!reduceMotion) count.animateTo(result.scorePct.toFloat(), spec) }
    LaunchedEffect(pop) { if (!reduceMotion) pop.animateTo(1f, spec) }
    LearnmateCard(
        modifier.graphicsLayer {
            scaleX = pop.value
            scaleY = pop.value
            alpha = ((pop.value - 0.9f) * 10f).coerceIn(0f, 1f)
        },
    ) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LearnmateChip(resultChip(test.kind, state.topic), ChipTone.Blue)
            Text(
                scoreLabel(count.value.roundToInt()),
                style =
                    MaterialTheme.typography.displayLarge.copy(
                        brush = LearnmateTheme.gradients.text,
                        fontSize = 96.sp,
                        fontWeight = FontWeight.ExtraBold,
                    ),
            )
            LearnmateChip(bandLine(result.band, result.right, result.total), ChipTone.Ok)
            Text(
                greeting(state.childName),
                color = colors.ink,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(pointsTile(result.points), "Points", Modifier.weight(1f))
                state.progress?.let {
                    StatTile("🔥 ${it.streakDays}", "Day streak", Modifier.weight(1f))
                    StatTile(levelTile(it.level.number), it.level.title, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    value: String,
    label: String,
    modifier: Modifier,
) {
    val colors = LearnmateTheme.colors
    Column(
        modifier.cardSurface(LearnmateTheme.surfaces, colors.card, LearnmateShapes.tile).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, color = colors.ink, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold))
        Text(label, color = colors.inkSoft, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Details(
    state: TestResultUiState,
    result: TestResultDto,
    onFinish: () -> Unit,
    onBonus: () -> Unit,
    modifier: Modifier,
) {
    val colors = LearnmateTheme.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        LearnmateCard(Modifier.fillMaxWidth()) {
            val wrong = state.wrong
            Text(
                if (wrong.isEmpty()) "Perfect score!" else "One to review",
                color = colors.ink,
                style = MaterialTheme.typography.titleLarge,
            )
            wrong.forEach { ReviewRow(it) }
        }
        state.newBadge?.let { BadgeCard(it) }
        TelegramNotice(result.gradeDelivery)
        if (state.bonusDone) {
            state.bonus?.let { LearnmateAlert(bonusLine(it.pointsSoFar), AlertTone.Ok) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton("Finish: ask a parent to end", onFinish, Modifier.weight(1f))
            if (!state.bonusDone) SecondaryButton("Keep studying: bonus challenge", onBonus, Modifier.weight(1f))
        }
    }
}

@Composable
private fun ReviewRow(question: TestQuestionDto) {
    val colors = LearnmateTheme.colors
    val right = question.correctIndex?.let { question.options.getOrNull(it) }
    val source = testSourceLine(question.source)
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.card, LearnmateShapes.button)
            .border(1.dp, colors.line, LearnmateShapes.button)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(question.prompt, color = colors.ink, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        right?.let { Text(rightAnswerLine(it), color = colors.inkSoft, style = MaterialTheme.typography.bodyLarge) }
        source?.let { Text(it, color = colors.inkSoft, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun BadgeCard(id: String) {
    val colors = LearnmateTheme.colors
    val (title, line) = badgeCard(id)
    LearnmateCard(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("🏅", fontSize = 36.sp)
            Column {
                Text(title, color = colors.ink, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                if (line.isNotEmpty()) Text(line, color = colors.inkSoft, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** Sent and pending are the Telegram line; a failed send is an amber note. No line when there is no grade message. */
@Composable
private fun TelegramNotice(delivery: String?) {
    val colors = LearnmateTheme.colors
    when (delivery) {
        "sent" -> TelegramLine(TELEGRAM_SENT)
        "pending" -> TelegramLine(TELEGRAM_PENDING)
        "retrying" ->
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(TELEGRAM_SAVED) }
                    append(TELEGRAM_RETRYING)
                },
                Modifier
                    .fillMaxWidth()
                    .background(colors.amberTint, LearnmateShapes.button)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                color = colors.amberText,
                style = MaterialTheme.typography.bodyMedium,
            )
    }
}

@Composable
fun TestResultRoute(
    container: AppContainer,
    onFinish: () -> Unit,
    onBonus: () -> Unit,
) {
    val session by container.sessionRepository.current.collectAsState(initial = null)
    val current = session ?: return
    val scope = rememberCoroutineScope()
    val controller =
        remember(current.id) {
            TestResultController(
                sessionId = current.id,
                testId = current.testId,
                badgesBefore =
                    container.badgesBeforeTest.value
                        ?.takeIf { it.first == current.id }
                        ?.second,
                bonusTestId =
                    container.bonusTest.value
                        ?.takeIf { it.first == current.id }
                        ?.second,
                assess = container.assessRepository,
                plans = container.planRepository,
                family = container.familyRepository,
                scope = scope,
            )
        }
    LaunchedEffect(controller) {
        container.testMissed.value = false
        controller.load()
    }
    val state by controller.state.collectAsState()
    val appearance by container.appearanceRepository.appearance.collectAsState(initial = null)
    val systemDark = isSystemInDarkTheme()
    val minutes by produceState(elapsedMinutes(current.startedAt, System.currentTimeMillis()), current.startedAt) {
        while (true) {
            value = elapsedMinutes(current.startedAt, System.currentTimeMillis())
            delay(30_000)
        }
    }
    TestResultScreen(
        state = state,
        dark = appearance?.isDark(systemDark) ?: systemDark,
        elapsedMinutes = minutes,
        reduceMotion = LocalContext.current.reduceMotion(),
        onDarkChange = { scope.launch { container.appearanceRepository.setAppearance(if (it) Appearance.Dark else Appearance.Light) } },
        onFinish = onFinish,
        onBonus = onBonus,
        onRetry = controller::load,
    )
}
