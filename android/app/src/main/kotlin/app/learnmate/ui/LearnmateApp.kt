package app.learnmate.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.learnmate.domain.MISSED_TEST_NOTE
import app.learnmate.ui.navigation.BonusTest
import app.learnmate.ui.navigation.EndSession
import app.learnmate.ui.navigation.FirstRun
import app.learnmate.ui.navigation.HandOver
import app.learnmate.ui.navigation.Mentor
import app.learnmate.ui.navigation.ParentGraph
import app.learnmate.ui.navigation.ParentHome
import app.learnmate.ui.navigation.PlaceholderScreen
import app.learnmate.ui.navigation.SessionGraph
import app.learnmate.ui.navigation.SessionHome
import app.learnmate.ui.navigation.Settings
import app.learnmate.ui.navigation.StartGraph
import app.learnmate.ui.navigation.Test
import app.learnmate.ui.navigation.TestResult
import app.learnmate.ui.navigation.TodaysMaterial
import app.learnmate.ui.theme.LearnmateTheme

@Composable
fun LearnmateApp(
    startGraph: StartGraph,
    // Keyed by startGraph so a saved back stack only restores under the start graph it was saved with.
    navController: NavHostController = key(startGraph) { rememberNavController() },
    firstRun: @Composable (onDone: () -> Unit, onSettings: () -> Unit) -> Unit = { _, _ -> PlaceholderScreen("S01", "First run") },
    parentHome: @Composable (onStart: () -> Unit, onSettings: () -> Unit) -> Unit = { _, _ -> PlaceholderScreen("S01", "Parent home") },
    todaysMaterial: @Composable (
        onBack: () -> Unit,
        onContinue: () -> Unit,
    ) -> Unit = { _, _ -> PlaceholderScreen("S02", "Today's material") },
    handOver: @Composable (onBack: () -> Unit, onStarted: () -> Unit) -> Unit = { _, _ -> PlaceholderScreen("S03", "Hand over") },
    sessionHome: @Composable (
        onLesson: () -> Unit,
        onTest: () -> Unit,
        onDone: (testMissed: Boolean) -> Unit,
    ) -> Unit = { _, _, _ -> PlaceholderScreen("S04", "Session home") },
    mentor: @Composable (onBack: () -> Unit, onReadyForTest: () -> Unit) -> Unit = { _, _ -> PlaceholderScreen("S05", "Mentor") },
    test: @Composable (onFinished: () -> Unit) -> Unit = { PlaceholderScreen("S06", "Test") },
    testResult: @Composable (onFinish: () -> Unit, onBonus: () -> Unit) -> Unit = { _, _ -> PlaceholderScreen("S07", "Test result") },
    bonusTest: @Composable (onFinished: () -> Unit, onCancel: () -> Unit) -> Unit = { _, _ -> PlaceholderScreen("S06", "Bonus challenge") },
    endSession: @Composable (
        testMissed: Boolean,
        openFallback: Boolean,
        onKeepStudying: () -> Unit,
        onHome: () -> Unit,
        onSettings: () -> Unit,
    ) -> Unit = { missed, _, _, _, _ ->
        PlaceholderScreen("S08", "End session", if (missed) MISSED_TEST_NOTE else null)
    },
    settings: @Composable (onBack: () -> Unit) -> Unit = { PlaceholderScreen("S09", "Settings") },
    // Draws the inactivity warning and S11 over the NavHost; `enabled` is true on the session screens except S08.
    sessionLock: @Composable (
        enabled: Boolean,
        onEndInstead: () -> Unit,
        onOpenFallback: () -> Unit,
        content: @Composable () -> Unit,
    ) -> Unit = { _, _, _, content -> content() },
    // Read when S11 opens S08, so the missed-test note survives the lock.
    testMissed: () -> Boolean = { false },
) {
    val entry by navController.currentBackStackEntryAsState()
    val lockEnabled =
        entry?.destination?.hierarchy?.any { it.hasRoute<SessionGraph>() } == true && entry?.destination?.hasRoute<EndSession>() != true
    Surface(modifier = Modifier.fillMaxSize(), color = LearnmateTheme.colors.paper) {
        sessionLock(
            lockEnabled,
            { navController.navigate(EndSession(testMissed())) },
            { navController.navigate(EndSession(testMissed(), openFallback = true)) },
        ) {
            NavHost(navController, startDestination = if (startGraph == StartGraph.Session) SessionGraph else ParentGraph) {
                navigation<ParentGraph>(startDestination = if (startGraph == StartGraph.FirstRun) FirstRun else ParentHome) {
                    composable<FirstRun> {
                        firstRun(
                            { navController.navigate(ParentHome) { popUpTo<FirstRun> { inclusive = true } } },
                            { navController.navigate(Settings) },
                        )
                    }
                    composable<ParentHome> {
                        parentHome({ navController.navigate(TodaysMaterial) }, { navController.navigate(Settings) })
                    }
                    composable<TodaysMaterial> { todaysMaterial({ navController.popBackStack() }, { navController.navigate(HandOver) }) }
                    composable<HandOver> {
                        handOver(
                            { navController.popBackStack() },
                            // The parent graph leaves the back stack, so Back on S04 can never return to S03 and its PIN.
                            { navController.navigate(SessionGraph) { popUpTo<ParentGraph> { inclusive = true } } },
                        )
                    }
                    composable<Settings> { settings { navController.popBackStack() } }
                }
                navigation<SessionGraph>(startDestination = SessionHome) {
                    sessionScreen<SessionHome> {
                        sessionHome(
                            { navController.navigate(Mentor) },
                            { navController.navigate(Test) },
                            { missed -> navController.navigate(EndSession(missed)) },
                        )
                    }
                    sessionScreen<Mentor> { mentor({ navController.popBackStack() }, { navController.navigate(Test) }) }
                    sessionScreen<Test> {
                        // S06 leaves the back stack so a finished test can't be reopened.
                        test { navController.navigate(TestResult) { popUpTo<Test> { inclusive = true } } }
                    }
                    sessionScreen<TestResult> {
                        testResult(
                            { navController.navigate(EndSession(testMissed = false)) },
                            { navController.navigate(BonusTest) },
                        )
                    }
                    // S07 stays underneath and reloads to show the bonus points.
                    sessionScreen<BonusTest> { bonusTest({ navController.popBackStack() }, { navController.popBackStack() }) }
                    sessionScreen<EndSession> {
                        // The session graph leaves the back stack, so nothing can return to a finished session.
                        val toParent: () -> Unit = { navController.navigate(ParentGraph) { popUpTo<SessionGraph> { inclusive = true } } }
                        endSession(
                            it.toRoute<EndSession>().testMissed,
                            it.toRoute<EndSession>().openFallback,
                            { navController.popBackStack() },
                            toParent,
                            {
                                toParent()
                                navController.navigate(Settings)
                            },
                        )
                    }
                }
            }
        }
    }
}

/** A session screen: back is swallowed, so the child can't leave the session or the app. */
private inline fun <reified T : Any> NavGraphBuilder.sessionScreen(noinline content: @Composable (NavBackStackEntry) -> Unit) {
    composable<T> {
        BackHandler(enabled = true) {}
        content(it)
    }
}
