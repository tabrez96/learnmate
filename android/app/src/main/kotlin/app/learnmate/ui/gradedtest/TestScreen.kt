package app.learnmate.ui.gradedtest

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.learnmate.AppContainer
import app.learnmate.data.api.ApiError
import app.learnmate.data.api.TestAnswerDto
import app.learnmate.data.api.TestDto
import app.learnmate.data.api.TestQuestionDto
import app.learnmate.data.assess.ChallengeKind
import app.learnmate.data.settings.Appearance
import app.learnmate.domain.feedbackHeadline
import app.learnmate.domain.pointsSoFarLabel
import app.learnmate.domain.questionLabel
import app.learnmate.domain.testKindChip
import app.learnmate.domain.testProgress
import app.learnmate.domain.testSourceLine
import app.learnmate.session.gradedtest.TestController
import app.learnmate.session.gradedtest.TestUiState
import app.learnmate.session.mentor.elapsedMinutes
import app.learnmate.ui.components.AlertTone
import app.learnmate.ui.components.AnswerOption
import app.learnmate.ui.components.AnswerState
import app.learnmate.ui.components.ChipTone
import app.learnmate.ui.components.GhostButton
import app.learnmate.ui.components.LearnmateAlert
import app.learnmate.ui.components.LearnmateCard
import app.learnmate.ui.components.LearnmateChip
import app.learnmate.ui.components.LearnmateProgressBar
import app.learnmate.ui.components.LearnmateTopBar
import app.learnmate.ui.components.PrimaryButton
import app.learnmate.ui.components.SecondaryButton
import app.learnmate.ui.components.SessionPill
import app.learnmate.ui.components.ThemeSwitch
import app.learnmate.ui.theme.LearnmateShapes
import app.learnmate.ui.theme.LearnmateSpacing
import app.learnmate.ui.theme.LearnmateTheme
import app.learnmate.ui.theme.pageBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val OPTION_LETTERS = "ABCD"
private const val TEST_STEP_PREFIX = "Daily test ·"

/** The design stacks the answer grid and the feedback row below this width. */
private val NARROW = 720.dp

@Composable
fun TestScreen(
    state: TestUiState,
    dark: Boolean,
    elapsedMinutes: Int,
    onDarkChange: (Boolean) -> Unit,
    onSelect: (Int) -> Unit,
    onCheck: () -> Unit,
    onNext: () -> Unit,
    onDismissError: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    /** Set on the bonus challenge: a way back to S07 when the challenge can't load. */
    onCancel: (() -> Unit)? = null,
) {
    val test = state.test
    Column(modifier.fillMaxSize().pageBackground(LearnmateTheme.colors.paper, LearnmateTheme.surfaces)) {
        LearnmateTopBar {
            if (test != null) LearnmateChip(testKindChip(test.kind), ChipTone.Blue)
            ThemeSwitch(dark, onDarkChange)
            SessionPill(elapsedMinutes)
        }
        val question = state.question
        when {
            test == null && state.loading ->
                Box(
                    Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
            test == null || question == null ->
                Column(
                    Modifier.fillMaxSize().padding(LearnmateSpacing.screenPaddingHorizontal),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    state.error?.let { LearnmateAlert(it, AlertTone.Error) }
                    SecondaryButton("Try again", onRetry)
                    onCancel?.let { SecondaryButton("Back to results", it) }
                }
            else -> Body(state, test, question, onSelect, onCheck, onNext, onDismissError, onCancel)
        }
    }
}

@Composable
private fun Body(
    state: TestUiState,
    test: TestDto,
    question: TestQuestionDto,
    onSelect: (Int) -> Unit,
    onCheck: () -> Unit,
    onNext: () -> Unit,
    onDismissError: () -> Unit,
    onCancel: (() -> Unit)?,
) {
    val colors = LearnmateTheme.colors
    val feedback = state.feedback
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 900.dp)
                .fillMaxWidth()
                .padding(vertical = LearnmateSpacing.screenPaddingVertical, horizontal = LearnmateSpacing.screenPaddingHorizontal),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    questionLabel(state.index, test.total),
                    Modifier.weight(1f),
                    color = colors.ink,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                LearnmateChip(pointsSoFarLabel(state.pointsSoFar), ChipTone.Ok)
            }
            LearnmateProgressBar(testProgress(state.index, test.total))
            LearnmateCard(Modifier.fillMaxWidth()) {
                Text(
                    question.prompt,
                    color = colors.ink,
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                )
                OptionGrid(question, state, onSelect)
            }
            state.error?.let {
                LearnmateAlert(it, AlertTone.Error)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    GhostButton("Dismiss", onDismissError)
                    onCancel?.let { SecondaryButton("Back to results", it) }
                }
            }
            if (feedback == null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    PrimaryButton("Check answer", onCheck, Modifier.width(260.dp), enabled = state.selected != null && !state.busy)
                }
            } else {
                FeedbackRow(feedback, test, onNext)
            }
        }
    }
}

@Composable
private fun OptionGrid(
    question: TestQuestionDto,
    state: TestUiState,
    onSelect: (Int) -> Unit,
) {
    val feedback = state.feedback
    val options = question.options.take(OPTION_LETTERS.length)
    val option: @Composable (Int, Modifier) -> Unit = { i, modifier ->
        val answerState =
            when {
                feedback != null && i == feedback.correctIndex -> AnswerState.Right
                feedback != null && i == state.selected -> AnswerState.Wrong
                feedback == null && i == state.selected -> AnswerState.Selected
                else -> AnswerState.Default
            }
        AnswerOption(OPTION_LETTERS[i], options[i], answerState, { onSelect(i) }, modifier, enabled = feedback == null && !state.busy)
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < NARROW) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                options.indices.forEach { option(it, Modifier.fillMaxWidth()) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                options.indices.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        // A lone option keeps its half-width cell; the empty cell stays empty.
                        pair.forEach { option(it, Modifier.weight(1f)) }
                        if (pair.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedbackRow(
    feedback: TestAnswerDto,
    test: TestDto,
    onNext: () -> Unit,
) {
    val colors = LearnmateTheme.colors
    val source = testSourceLine(feedback.source)
    val message: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier.background(colors.greenTint, LearnmateShapes.button).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(feedbackHeadline(feedback.correct, feedback.pointsSoFar - test.pointsSoFar))
                    }
                    append(" ")
                    append(feedback.explanation)
                    if (source != null) {
                        append(" ")
                        withStyle(
                            SpanStyle(fontSize = MaterialTheme.typography.bodySmall.fontSize, color = colors.inkSoft),
                        ) { append(source) }
                    }
                },
                color = colors.greenText,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < NARROW) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                message(Modifier.fillMaxWidth())
                PrimaryButton("Next question", onNext, Modifier.fillMaxWidth())
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                message(Modifier.weight(1f))
                PrimaryButton("Next question", onNext, Modifier.width(220.dp))
            }
        }
    }
}

@Composable
fun TestRoute(
    container: AppContainer,
    onFinished: () -> Unit,
    /** The ungraded bonus challenge: same screen, no pause label and no badge snapshot. */
    bonus: Boolean = false,
    onCancel: (() -> Unit)? = null,
) {
    val session by container.sessionRepository.current.collectAsState(initial = null)
    val current = session ?: return
    val scope = rememberCoroutineScope()
    val controller =
        remember(current.id, bonus) {
            TestController(
                current.id,
                current.testId,
                container.assessRepository,
                scope,
                if (bonus) ChallengeKind.BONUS else null,
            )
        }
    LaunchedEffect(controller) {
        // The snapshot has to predate the first answer, so S07 can tell which badge the test added.
        if (!bonus && container.badgesBeforeTest.value?.first != current.id) {
            try {
                container.badgesBeforeTest.value = current.id to container.planRepository.progress().badges
            } catch (e: ApiError) {
                // No snapshot: S07 simply shows no badge card.
            }
        }
        controller.load()
    }
    val state by controller.state.collectAsState()
    if (bonus) {
        LaunchedEffect(state.test?.id) { state.test?.let { container.bonusTest.value = current.id to it.id } }
    }
    LaunchedEffect(state.index, state.test) {
        if (!bonus) {
            state.test?.let { container.pausedStep.value = "$TEST_STEP_PREFIX question ${state.index + 1} of ${it.questions.size}" }
        }
    }
    // The question label is only true while the test is on screen.
    DisposableEffect(Unit) {
        onDispose { container.pausedStep.update { if (it?.startsWith(TEST_STEP_PREFIX) == true) null else it } }
    }
    LaunchedEffect(state.finished) {
        if (state.finished) {
            if (!bonus) container.testMissed.value = false
            onFinished()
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
    TestScreen(
        state = state,
        dark = appearance?.isDark(systemDark) ?: systemDark,
        elapsedMinutes = minutes,
        onDarkChange = { scope.launch { container.appearanceRepository.setAppearance(if (it) Appearance.Dark else Appearance.Light) } },
        onSelect = controller::select,
        onCheck = controller::check,
        onNext = controller::next,
        onDismissError = controller::dismissError,
        onRetry = controller::load,
        onCancel = if (bonus) onCancel else null,
    )
}
