package app.learnmate.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.learnmate.AppContainer
import app.learnmate.data.api.HomeDto
import app.learnmate.data.api.TestRowDto
import app.learnmate.data.home.grade
import app.learnmate.data.settings.Appearance
import app.learnmate.ui.components.AlertTone
import app.learnmate.ui.components.ChipTone
import app.learnmate.ui.components.GhostButton
import app.learnmate.ui.components.GradientHeroCard
import app.learnmate.ui.components.HeroButton
import app.learnmate.ui.components.LearnmateAlert
import app.learnmate.ui.components.LearnmateCard
import app.learnmate.ui.components.LearnmateChip
import app.learnmate.ui.components.LearnmateTopBar
import app.learnmate.ui.components.SecondaryButton
import app.learnmate.ui.components.StatTile
import app.learnmate.ui.components.TelegramLine
import app.learnmate.ui.components.ThemeSwitch
import app.learnmate.ui.theme.LearnmateShapes
import app.learnmate.ui.theme.LearnmateSpacing
import app.learnmate.ui.theme.LearnmateTheme
import app.learnmate.ui.theme.pageBackground
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

@Composable
fun ParentHomeScreen(
    state: ParentHomeUiState,
    dark: Boolean,
    now: ZonedDateTime,
    onDarkChange: (Boolean) -> Unit,
    onSettings: () -> Unit,
    onStart: () -> Unit,
    onAllResults: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().pageBackground(LearnmateTheme.colors.paper, LearnmateTheme.surfaces)) {
        LearnmateTopBar {
            ThemeSwitch(dark, onDarkChange)
            GhostButton("Settings", onSettings)
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val compact = maxWidth < 720.dp
            val root =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        vertical = LearnmateSpacing.screenPaddingVertical,
                        horizontal = LearnmateSpacing.screenPaddingHorizontal,
                    ).then(if (state.showSkeleton) Modifier.testTag("homeSkeleton") else Modifier)
            val home = state.home
            val main: @Composable ColumnScope.() -> Unit = {
                Header(home)
                if (state.showSkeleton) {
                    SkeletonStats(compact)
                    SkeletonCard(Modifier.fillMaxWidth().height(220.dp), 3)
                } else {
                    if (home != null) Stats(home, compact)
                    TodayCard(home, compact, onStart)
                }
                RecentTests(state, now, onAllResults, onRetry)
            }
            val side: @Composable ColumnScope.() -> Unit = {
                when {
                    state.showSkeleton -> SkeletonCard(Modifier.fillMaxWidth(), 2)
                    home != null -> {
                        home.nextExam?.let { ExamCard(it.subjectName, it.date, onSettings) }
                        TelegramLine(telegramText(home.telegramHandle))
                    }
                }
            }
            // ux.md: screens stack into one column below 720 dp; reading order is also focus order.
            if (compact) {
                Column(root, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    main()
                    side()
                }
            } else {
                Row(root, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Column(Modifier.weight(1.55f), verticalArrangement = Arrangement.spacedBy(16.dp), content = main)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp), content = side)
                }
            }
        }
    }
}

@Composable
private fun Header(home: HomeDto?) {
    val colors = LearnmateTheme.colors
    Column {
        Text(
            greeting(home?.childName),
            Modifier.semantics { heading() },
            color = colors.ink,
            style = MaterialTheme.typography.headlineLarge,
        )
        if (home != null) {
            Text(levelLine(home.grade, home.level), color = colors.inkSoft, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun Stats(
    home: HomeDto,
    compact: Boolean,
) {
    val tiles: List<@Composable (Modifier) -> Unit> =
        listOf(
            { StatTile(streakValue(home.streakDays), "Streak", it, icon = "🔥") },
            { StatTile(sessionsValue(home.sessionsThisWeek, home.daysThisWeek), "Sessions this week", it) },
            { StatTile(averageValue(home.averageGrade), "Average grade", it) },
            { StatTile(home.points.toString(), "Points", it, icon = "⭐") },
        )
    TileGrid(compact, tiles)
}

@Composable
private fun TileGrid(
    compact: Boolean,
    tiles: List<@Composable (Modifier) -> Unit>,
) {
    val rows = if (compact) tiles.chunked(2) else listOf(tiles)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { it(Modifier.weight(1f)) }
            }
        }
    }
}

/** Takes only the child name and today's status: the card never names a chapter or topic. */
@Composable
private fun TodayCard(
    home: HomeDto?,
    compact: Boolean,
    onStart: () -> Unit,
) {
    GradientHeroCard(Modifier.fillMaxWidth().testTag("today")) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            LearnmateChip("Today", ChipTone.OnHero)
            home?.let { todayChip(it.today).let { (text, tone) -> LearnmateChip(text, tone) } }
        }
        Text(
            todayQuestion(home?.childName),
            Modifier.semantics { heading() },
            color = Color.White,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
        )
        Text(
            TODAY_BODY,
            if (compact) Modifier else Modifier.fillMaxWidth(0.85f),
            color = Color.White,
            style = MaterialTheme.typography.bodyLarge,
        )
        if (home != null && todayStatus(home.today) == TodayStatus.Done) {
            SecondaryButton(startLabel(home.today), onStart)
        } else {
            HeroButton("Start today's session", onStart)
        }
    }
}

@Composable
private fun RecentTests(
    state: ParentHomeUiState,
    now: ZonedDateTime,
    onAllResults: () -> Unit,
    onRetry: () -> Unit,
) {
    val colors = LearnmateTheme.colors
    LearnmateCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Recent tests", Modifier.semantics { heading() }, color = colors.ink, style = MaterialTheme.typography.titleLarge)
            if (state.canShowAll) GhostButton("All results", onAllResults, enabled = !state.allLoading)
        }
        when {
            state.showSkeleton -> repeat(3) { Block(Modifier.fillMaxWidth().height(48.dp)) }
            state.resultsFailed -> {
                LearnmateAlert(RESULTS_ERROR, AlertTone.Error)
                GhostButton("Try again", onRetry)
            }
            state.rows.isEmpty() && state.home != null ->
                Text(NO_TESTS, color = colors.inkSoft, style = MaterialTheme.typography.bodyLarge)
            else ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.rows.forEach { TestRow(it, now) }
                }
        }
    }
}

@Composable
private fun TestRow(
    row: TestRowDto,
    now: ZonedDateTime,
) {
    val colors = LearnmateTheme.colors
    val time = testTime(row.finishedAt, now)
    Row(
        Modifier
            .fillMaxWidth()
            .border(1.dp, colors.line, LearnmateShapes.button)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(testTitle(row), color = colors.ink, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
            if (time.isNotEmpty()) Text(time, color = colors.inkSoft, style = MaterialTheme.typography.bodySmall)
        }
        gradeChip(row.grade)?.let { (text, tone) -> LearnmateChip(text, tone) }
    }
}

@Composable
private fun ExamCard(
    subject: String,
    date: String,
    onEdit: () -> Unit,
) {
    val colors = LearnmateTheme.colors
    LearnmateCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Exam soon", Modifier.semantics { heading() }, color = colors.ink, style = MaterialTheme.typography.titleLarge)
            GhostButton("Edit", onEdit)
        }
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(subject) }
                append(" · ")
                append(examDate(date))
            },
            color = colors.ink,
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(EXAM_NOTE, color = colors.inkSoft, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Block(modifier: Modifier) {
    Box(modifier.background(LearnmateTheme.colors.line, LearnmateShapes.button))
}

@Composable
private fun SkeletonCard(
    modifier: Modifier,
    blocks: Int,
) {
    LearnmateCard(modifier) { repeat(blocks) { Block(Modifier.fillMaxWidth(if (it == 0) 0.6f else 1f).height(28.dp)) } }
}

@Composable
private fun SkeletonStats(compact: Boolean) {
    val tile: @Composable (Modifier) -> Unit = {
        LearnmateCard(it) {
            Block(Modifier.fillMaxWidth(0.6f).height(28.dp))
            Block(Modifier.fillMaxWidth(0.8f).height(14.dp))
        }
    }
    TileGrid(compact, List(4) { tile })
}

@Composable
fun ParentHomeRoute(
    container: AppContainer,
    onStart: () -> Unit,
    onSettings: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val controller = remember { ParentHomeController(container.homeRepository, scope) }
    // Runs each time S01 is entered, so it refreshes after a session.
    LaunchedEffect(controller) { controller.load() }
    val state by controller.state.collectAsState()
    val appearance by container.appearanceRepository.appearance.collectAsState(initial = null)
    val systemDark = isSystemInDarkTheme()
    ParentHomeScreen(
        state = state,
        dark = appearance?.isDark(systemDark) ?: systemDark,
        now = remember { ZonedDateTime.now() },
        onDarkChange = { scope.launch { container.appearanceRepository.setAppearance(if (it) Appearance.Dark else Appearance.Light) } },
        onSettings = onSettings,
        onStart = onStart,
        onAllResults = controller::showAll,
        onRetry = controller::retry,
    )
}
