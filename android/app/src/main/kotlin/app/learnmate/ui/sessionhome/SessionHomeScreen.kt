package app.learnmate.ui.sessionhome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.learnmate.AppContainer
import app.learnmate.data.api.PlanDto
import app.learnmate.data.api.ProgressDto
import app.learnmate.data.assess.ChallengeKind
import app.learnmate.data.settings.Appearance
import app.learnmate.domain.PrimaryAction
import app.learnmate.domain.heroLine
import app.learnmate.domain.heroTitle
import app.learnmate.domain.levelFraction
import app.learnmate.domain.levelLine
import app.learnmate.domain.nextLevelLine
import app.learnmate.domain.pointsChip
import app.learnmate.domain.primaryAction
import app.learnmate.domain.primaryLabel
import app.learnmate.domain.resumesTest
import app.learnmate.domain.stepState
import app.learnmate.domain.stepSubtitle
import app.learnmate.domain.stepTitle
import app.learnmate.domain.surpriseBanner
import app.learnmate.domain.testMissed
import app.learnmate.session.home.QuizState
import app.learnmate.session.home.SessionHomeController
import app.learnmate.session.home.SessionHomeUiState
import app.learnmate.session.home.isComplete
import app.learnmate.session.mentor.elapsedMinutes
import app.learnmate.ui.components.AlertTone
import app.learnmate.ui.components.AnswerOption
import app.learnmate.ui.components.AnswerState
import app.learnmate.ui.components.ChipTone
import app.learnmate.ui.components.GhostButton
import app.learnmate.ui.components.GradientHeroCard
import app.learnmate.ui.components.LearnmateAlert
import app.learnmate.ui.components.LearnmateCard
import app.learnmate.ui.components.LearnmateChip
import app.learnmate.ui.components.LearnmateDialogHost
import app.learnmate.ui.components.LearnmateProgressBar
import app.learnmate.ui.components.LearnmateTopBar
import app.learnmate.ui.components.PrimaryButton
import app.learnmate.ui.components.SecondaryButton
import app.learnmate.ui.components.SessionPill
import app.learnmate.ui.components.StatTile
import app.learnmate.ui.components.StepRow
import app.learnmate.ui.components.ThemeSwitch
import app.learnmate.ui.theme.LearnmateShapes
import app.learnmate.ui.theme.LearnmateSpacing
import app.learnmate.ui.theme.LearnmateTheme
import app.learnmate.ui.theme.cardSurface
import app.learnmate.ui.theme.pageBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val OPTION_LETTERS = "ABCD"

@Composable
fun SessionHomeScreen(
    state: SessionHomeUiState,
    dark: Boolean,
    elapsedMinutes: Int,
    today: LocalDate,
    onDarkChange: (Boolean) -> Unit,
    onPrimary: (PrimaryAction) -> Unit,
    onChallenge: () -> Unit,
    onDone: () -> Unit,
    onSelect: (Int) -> Unit,
    onCheck: () -> Unit,
    onNext: () -> Unit,
    onDismissQuiz: () -> Unit,
    onDismissError: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val quiz = state.quiz
    LearnmateDialogHost(
        title = quiz?.let { if (it.kind == ChallengeKind.WARMUP) "Warm-up challenge" else "Challenge" },
        onDismiss = onDismissQuiz,
        content = {
            Column(modifier.fillMaxSize().pageBackground(LearnmateTheme.colors.paper, LearnmateTheme.surfaces)) {
                LearnmateTopBar {
                    ThemeSwitch(dark, onDarkChange)
                    SessionPill(elapsedMinutes)
                }
                Body(state, today, onPrimary, onChallenge, onDone, onDismissError, onRetry)
            }
        },
        dialog = { if (quiz != null) QuizDialog(quiz, state.error, onSelect, onCheck, onNext, onDismissError) },
    )
}

@Composable
private fun Body(
    state: SessionHomeUiState,
    today: LocalDate,
    onPrimary: (PrimaryAction) -> Unit,
    onChallenge: () -> Unit,
    onDone: () -> Unit,
    onDismissError: () -> Unit,
    onRetry: () -> Unit,
) {
    val plan = state.plan
    if (plan == null) {
        Column(
            Modifier.fillMaxSize().padding(LearnmateSpacing.screenPaddingHorizontal),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                state.error?.let { LearnmateAlert(it, AlertTone.Error) }
                SecondaryButton("Try again", onRetry)
            }
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val padding =
            Modifier.padding(
                vertical = LearnmateSpacing.screenPaddingVertical,
                horizontal = LearnmateSpacing.screenPaddingHorizontal,
            )
        val left: @Composable (Modifier) -> Unit = { LeftColumn(state, plan, onChallenge, it) }
        val right: @Composable (Modifier) -> Unit = { PlanCard(state, plan, today, onPrimary, onDone, onDismissError, it) }
        // The design stacks the two columns into one below 840 dp.
        if (maxWidth < 840.dp) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(padding),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                left(Modifier.fillMaxWidth())
                right(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(padding),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                left(Modifier.weight(0.62f))
                right(Modifier.weight(0.38f))
            }
        }
    }
}

@Composable
private fun LeftColumn(
    state: SessionHomeUiState,
    plan: PlanDto,
    onChallenge: () -> Unit,
    modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Hero(state, plan)
        state.progress?.let { Stats(it) }
        ChallengeCard(state, onChallenge)
    }
}

@Composable
private fun Hero(
    state: SessionHomeUiState,
    plan: PlanDto,
) {
    val level = state.progress?.level
    GradientHeroCard(Modifier.fillMaxWidth()) {
        Text(heroTitle(state.childName, plan), color = Color.White, style = MaterialTheme.typography.headlineLarge)
        Text(heroLine(plan), color = Color.White.copy(alpha = 0.92f), style = MaterialTheme.typography.bodyLarge)
        if (level != null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    levelLine(level),
                    Modifier.weight(1f),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                Text(nextLevelLine(level), color = Color.White.copy(alpha = 0.92f), style = MaterialTheme.typography.bodySmall)
            }
            LearnmateProgressBar(
                levelFraction(state.progress.points, level),
                track = Color.White.copy(alpha = 0.25f),
                fill = LearnmateTheme.gradients.gold,
            )
        }
    }
}

@Composable
private fun Stats(progress: ProgressDto) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        StatTile("${progress.streakDays}", "Day streak", Modifier.weight(1f), icon = "🔥")
        StatTile("${progress.points}", "Points", Modifier.weight(1f), icon = "⭐")
        StatTile("${progress.badgeCount}", "Badges", Modifier.weight(1f), icon = "🏅")
    }
}

@Composable
private fun ChallengeCard(
    state: SessionHomeUiState,
    onChallenge: () -> Unit,
) {
    val colors = LearnmateTheme.colors
    val result = state.challengeResult
    val body =
        when {
            result == null -> "One quick question from an earlier chapter. Get it right for +10."
            result > 0 -> "Challenge done: +$result points."
            else -> "Challenge done. Try again tomorrow!"
        }
    val enabled = result == null && !state.starting
    Row(
        Modifier
            .fillMaxWidth()
            .testTag("challenge-card")
            .cardSurface(LearnmateTheme.surfaces, colors.card)
            .clickable(enabled = enabled, role = Role.Button, onClick = onChallenge)
            .padding(LearnmateSpacing.cardPadding),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("🎯", style = MaterialTheme.typography.headlineMedium)
        Column {
            Text("Challenge", color = colors.ink, style = MaterialTheme.typography.titleMedium)
            Text(body, color = colors.inkSoft, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun PlanCard(
    state: SessionHomeUiState,
    plan: PlanDto,
    today: LocalDate,
    onPrimary: (PrimaryAction) -> Unit,
    onDone: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier,
) {
    val colors = LearnmateTheme.colors
    val examDate = plan.examDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val label = primaryLabel(plan)
    val action = primaryAction(plan)
    LearnmateCard(modifier) {
        if (plan.testKind == "surprise" && examDate != null) {
            val questions = plan.steps.firstOrNull { it.key == "test" }?.questionCount ?: 0
            val banner = surpriseBanner(plan.subject, examDate, today, questions)
            Box(
                Modifier.fillMaxWidth().background(colors.amberTint, LearnmateShapes.button).padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Surprise test! ") }
                        append(banner)
                    },
                    color = colors.amberText,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        // While a quiz is open the error shows inside its dialog.
        state.error.takeIf { state.quiz == null }?.let {
            LearnmateAlert(it, AlertTone.Error)
            GhostButton("Dismiss", onDismissError)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Today's plan", Modifier.weight(1f), color = colors.ink, style = MaterialTheme.typography.titleLarge)
            if (plan.testKind == "test_only") LearnmateChip("Test only", ChipTone.Blue)
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            plan.steps.forEachIndexed { i, step ->
                StepRow(
                    number = i + 1,
                    title = stepTitle(step),
                    subtitle = stepSubtitle(step, plan.chapterCount),
                    state = stepState(step, plan.currentStep),
                    trailing = pointsChip(step)?.let { chip -> { LearnmateChip(chip, ChipTone.Ok) } },
                )
            }
        }
        if (label != null && action != null) PrimaryButton(label, { onPrimary(action) }, Modifier.fillMaxWidth(), enabled = !state.starting)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            GhostButton("I'm done: ask a parent to end", onDone)
        }
    }
}

@Composable
private fun QuizDialog(
    quiz: QuizState,
    error: String?,
    onSelect: (Int) -> Unit,
    onCheck: () -> Unit,
    onNext: () -> Unit,
    onDismissError: () -> Unit,
) {
    val colors = LearnmateTheme.colors
    val question = quiz.test.questions.getOrNull(quiz.index) ?: return
    val feedback = quiz.feedback
    val points = feedback?.pointsSoFar ?: quiz.test.pointsSoFar
    Row(Modifier.fillMaxWidth()) {
        Text(
            "Question ${quiz.index + 1} of ${quiz.test.total}",
            Modifier.weight(1f),
            color = colors.inkSoft,
            style = MaterialTheme.typography.labelLarge,
        )
        Text("$points points so far", color = colors.inkSoft, style = MaterialTheme.typography.labelLarge)
    }
    Text(question.prompt, color = colors.ink, style = MaterialTheme.typography.titleMedium)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        question.options.take(OPTION_LETTERS.length).forEachIndexed { i, text ->
            val answerState =
                when {
                    feedback != null && i == feedback.correctIndex -> AnswerState.Right
                    feedback != null && i == quiz.selected -> AnswerState.Wrong
                    feedback == null && i == quiz.selected -> AnswerState.Selected
                    else -> AnswerState.Default
                }
            AnswerOption(
                OPTION_LETTERS[i],
                text,
                answerState,
                { onSelect(i) },
                Modifier.fillMaxWidth(),
                enabled = feedback == null && !quiz.busy,
            )
        }
    }
    error?.let {
        LearnmateAlert(it, AlertTone.Error)
        GhostButton("Dismiss", onDismissError)
    }
    if (feedback != null) {
        val gained = feedback.pointsSoFar - quiz.test.pointsSoFar
        val headline =
            if (!feedback.correct) {
                "Not quite"
            } else if (gained > 0) {
                "Correct! +$gained"
            } else {
                "Correct!"
            }
        Text(headline, color = if (feedback.correct) colors.greenText else colors.redText, style = MaterialTheme.typography.titleMedium)
        Text(feedback.explanation, color = colors.inkSoft, style = MaterialTheme.typography.bodyMedium)
        PrimaryButton(if (feedback.isComplete()) "Finish" else "Next question", onNext, Modifier.fillMaxWidth())
    } else {
        PrimaryButton("Check answer", onCheck, Modifier.fillMaxWidth(), enabled = quiz.selected != null && !quiz.busy)
    }
}

@Composable
fun SessionHomeRoute(
    container: AppContainer,
    onLesson: () -> Unit,
    onTest: () -> Unit,
    onDone: (testMissed: Boolean) -> Unit,
) {
    val session by container.sessionRepository.current.collectAsState(initial = null)
    val current = session ?: return
    val scope = rememberCoroutineScope()
    val controller =
        remember(current.id) {
            SessionHomeController(
                current.id,
                container.planRepository,
                container.assessRepository,
                { container.familyRepository.get()?.childName },
                scope,
            )
        }
    LaunchedEffect(controller) { controller.load() }
    LaunchedEffect(Unit) { container.pausedStep.value = "Today's plan" }
    val state by controller.state.collectAsState()
    LaunchedEffect(state.plan) { container.testMissed.value = state.plan?.let(::testMissed) ?: true }
    // After a restart the session opens on S04; a test in progress sends the student straight back to it.
    var resumeChecked by rememberSaveable(current.id) { mutableStateOf(false) }
    LaunchedEffect(state.plan) {
        val plan = state.plan ?: return@LaunchedEffect
        if (!resumeChecked) {
            resumeChecked = true
            if (resumesTest(current.testId, plan)) onTest()
        }
    }
    val appearance by container.appearanceRepository.appearance.collectAsState(initial = null)
    val systemDark = isSystemInDarkTheme()
    val minutes by produceState(elapsedMinutes(current.startedAt, System.currentTimeMillis()), current.startedAt) {
        while (true) {
            value = elapsedMinutes(current.startedAt, System.currentTimeMillis())
            delay(30_000)
        }
    }
    SessionHomeScreen(
        state = state,
        dark = appearance?.isDark(systemDark) ?: systemDark,
        elapsedMinutes = minutes,
        today = LocalDate.now(),
        onDarkChange = { scope.launch { container.appearanceRepository.setAppearance(if (it) Appearance.Dark else Appearance.Light) } },
        onPrimary = {
            when (it) {
                PrimaryAction.WarmUp -> controller.startWarmUp()
                PrimaryAction.Lesson -> onLesson()
                PrimaryAction.Test -> onTest()
            }
        },
        onChallenge = controller::startChallenge,
        onDone = { onDone(state.plan?.let(::testMissed) ?: true) },
        onSelect = controller::select,
        onCheck = controller::check,
        onNext = controller::next,
        onDismissQuiz = controller::dismissQuiz,
        onDismissError = controller::dismissError,
        onRetry = controller::load,
    )
}
