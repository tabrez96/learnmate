package app.learnmate.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import app.learnmate.domain.MISSED_TEST_NOTE
import app.learnmate.ui.components.GhostButton
import app.learnmate.ui.navigation.BonusTest
import app.learnmate.ui.navigation.EndSession
import app.learnmate.ui.navigation.FirstRun
import app.learnmate.ui.navigation.HandOver
import app.learnmate.ui.navigation.Mentor
import app.learnmate.ui.navigation.ParentGraph
import app.learnmate.ui.navigation.ParentHome
import app.learnmate.ui.navigation.SessionGraph
import app.learnmate.ui.navigation.SessionHome
import app.learnmate.ui.navigation.Settings
import app.learnmate.ui.navigation.StartGraph
import app.learnmate.ui.navigation.Test
import app.learnmate.ui.navigation.TestResult
import app.learnmate.ui.navigation.TodaysMaterial
import app.learnmate.ui.theme.LearnmateTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LearnmateAppTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var nav: NavHostController

    private fun launch(start: StartGraph) {
        compose.setContent {
            nav = rememberNavController()
            LearnmateTheme { LearnmateApp(start, nav) }
        }
    }

    private fun pressBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @org.junit.Test
    fun opensParentGraphWithoutSession() {
        launch(StartGraph.Parent)
        compose.onNodeWithText("S01 Parent home").assertIsDisplayed()
    }

    @org.junit.Test
    fun opensFirstRunWhenSetupIncomplete() {
        launch(StartGraph.FirstRun)
        compose.onNodeWithText("S01 First run").assertIsDisplayed()
    }

    @org.junit.Test
    fun firstRunDoneOpensParentHome() {
        compose.setContent {
            nav = rememberNavController()
            LearnmateTheme {
                LearnmateApp(StartGraph.FirstRun, nav, firstRun = { done, _ -> GhostButton("Finish", done) })
            }
        }
        compose.onNodeWithText("Finish").performClick()
        compose.onNodeWithText("S01 Parent home").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("S01 First run").assertDoesNotExist()
        assertTrue(compose.activity.isFinishing)
    }

    @org.junit.Test
    fun parentHomeStartsSessionAndOpensSettings() {
        compose.setContent {
            nav = rememberNavController()
            LearnmateTheme {
                LearnmateApp(
                    StartGraph.Parent,
                    nav,
                    parentHome = { start, settings ->
                        Column {
                            GhostButton("Start", start)
                            GhostButton("Edit", settings)
                        }
                    },
                )
            }
        }
        compose.onNodeWithText("Start").performClick()
        compose.onNodeWithText("S02 Today's material").assertIsDisplayed()
        pressBack()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("S09 Settings").assertIsDisplayed()
    }

    @org.junit.Test
    fun settingsSlotIsUsedAndBackPopsIt() {
        compose.setContent {
            nav = rememberNavController()
            LearnmateTheme {
                LearnmateApp(
                    StartGraph.Parent,
                    nav,
                    parentHome = { _, settings -> GhostButton("Edit", settings) },
                    settings = { back -> GhostButton("Settings slot", back) },
                )
            }
        }
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("Settings slot").assertIsDisplayed()
        compose.onNodeWithText("Settings slot").performClick()
        compose.onNodeWithText("Edit").assertIsDisplayed()
    }

    @org.junit.Test
    fun opensSessionGraphWithSession() {
        launch(StartGraph.Session)
        compose.onNodeWithText("S04 Session home").assertIsDisplayed()
    }

    @org.junit.Test
    fun backDoesNothingInSession() {
        launch(StartGraph.Session)
        pressBack()
        compose.onNodeWithText("S04 Session home").assertIsDisplayed()
        assertFalse(compose.activity.isFinishing)
    }

    @org.junit.Test
    fun backDoesNothingDeeperInSession() {
        launch(StartGraph.Session)
        compose.runOnUiThread { nav.navigate(Mentor) }
        compose.waitForIdle()
        pressBack()
        compose.onNodeWithText("S05 Mentor").assertIsDisplayed()
    }

    @org.junit.Test
    fun testSlotFinishOpensTestResult() {
        compose.setContent {
            nav = rememberNavController()
            LearnmateTheme {
                LearnmateApp(StartGraph.Session, nav, test = { finished -> GhostButton("Finish", finished) })
            }
        }
        compose.runOnUiThread { nav.navigate(Test) }
        compose.waitForIdle()
        compose.onNodeWithText("Finish").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("S07 Test result").assertIsDisplayed()
        assertFalse(nav.currentBackStack.value.any { it.destination.hasRoute<Test>() })
    }

    @org.junit.Test
    fun testResultFinishOpensEndSession() {
        compose.setContent {
            nav = rememberNavController()
            LearnmateTheme {
                LearnmateApp(StartGraph.Session, nav, testResult = { finish, _ -> GhostButton("Finish", finish) })
            }
        }
        compose.runOnUiThread { nav.navigate(TestResult) }
        compose.waitForIdle()
        compose.onNodeWithText("Finish").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("S08 End session").assertIsDisplayed()
    }

    @org.junit.Test
    fun testResultBonusRunsAndReturnsToTheResult() {
        compose.setContent {
            nav = rememberNavController()
            LearnmateTheme {
                LearnmateApp(
                    StartGraph.Session,
                    nav,
                    testResult = { _, bonus -> GhostButton("Result bonus", bonus) },
                    bonusTest = { finished, _ -> GhostButton("Bonus done", finished) },
                )
            }
        }
        compose.runOnUiThread { nav.navigate(TestResult) }
        compose.waitForIdle()
        compose.onNodeWithText("Result bonus").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Bonus done").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Result bonus").assertIsDisplayed()
    }

    @org.junit.Test
    fun bonusPlaceholderIsS06() {
        launch(StartGraph.Session)
        compose.runOnUiThread { nav.navigate(BonusTest) }
        compose.waitForIdle()
        compose.onNodeWithText("S06 Bonus challenge").assertIsDisplayed()
    }

    @org.junit.Test
    fun backDoesNothingOnTest() {
        launch(StartGraph.Session)
        compose.runOnUiThread { nav.navigate(Test) }
        compose.waitForIdle()
        pressBack()
        compose.onNodeWithText("S06 Test").assertIsDisplayed()
        assertFalse(compose.activity.isFinishing)
    }

    @org.junit.Test
    fun startFromHandOverOpensSessionGraph() {
        compose.setContent {
            nav = rememberNavController()
            LearnmateTheme {
                LearnmateApp(StartGraph.Parent, nav, handOver = { _, started -> GhostButton("Go", started) })
            }
        }
        compose.runOnUiThread { nav.navigate(HandOver) }
        compose.waitForIdle()
        compose.onNodeWithText("Go").performClick()
        compose.onNodeWithText("S04 Session home").assertIsDisplayed()
        assertTrue(nav.currentBackStack.value.none { it.destination.route == HandOver::class.qualifiedName })
        pressBack()
        compose.onNodeWithText("S04 Session home").assertIsDisplayed()
    }

    private fun restoreWith(
        first: StartGraph,
        second: StartGraph,
    ) {
        val tester = StateRestorationTester(compose)
        // Plain var, not state: changing it must not recompose (and save) the second graph before the restore.
        var start = first
        tester.setContent { LearnmateTheme { LearnmateApp(start) } }
        compose.waitForIdle()
        start = second
        tester.emulateSavedInstanceStateRestore()
        compose.waitForIdle()
    }

    @org.junit.Test
    fun savedSessionStackDoesNotOverrideParentStart() {
        restoreWith(StartGraph.Session, StartGraph.Parent)
        compose.onNodeWithText("S01 Parent home").assertIsDisplayed()
    }

    @org.junit.Test
    fun savedParentStackDoesNotOverrideSessionStart() {
        restoreWith(StartGraph.Parent, StartGraph.Session)
        compose.onNodeWithText("S04 Session home").assertIsDisplayed()
    }

    @org.junit.Test
    fun graphsHoldTheirScreens() {
        launch(StartGraph.Parent)
        val session = nav.graph.findNode<SessionGraph>() as NavGraph
        val parent = nav.graph.findNode<ParentGraph>() as NavGraph
        assertEquals(
            setOf(SessionHome, Mentor, Test, TestResult, BonusTest, EndSession()).map { it::class.qualifiedName }.toSet(),
            session.map { it.route?.substringBefore('?') }.toSet(),
        )
        assertEquals(
            setOf(FirstRun, ParentHome, TodaysMaterial, HandOver, Settings).map { it::class.qualifiedName }.toSet(),
            parent.map { it.route }.toSet(),
        )
    }

    @org.junit.Test
    fun sessionLockSlotWrapsTheSessionGraphOnly() {
        var enabled: Boolean? = null
        compose.setContent {
            nav = rememberNavController()
            LearnmateTheme {
                LearnmateApp(
                    StartGraph.Session,
                    nav,
                    sessionLock = { on, _, _, content ->
                        enabled = on
                        content()
                    },
                    endSession = { _, _, _, _, _ -> Text("S08 slot") },
                )
            }
        }
        compose.waitForIdle()
        assertEquals(true, enabled)
        compose.runOnUiThread { nav.navigate(EndSession()) }
        compose.waitForIdle()
        assertEquals(false, enabled)
        compose.runOnUiThread { nav.navigate(ParentGraph) }
        compose.waitForIdle()
        assertEquals(false, enabled)
    }

    private fun launchWithDone(missed: Boolean) {
        compose.setContent {
            nav = rememberNavController()
            LearnmateTheme {
                LearnmateApp(
                    StartGraph.Session,
                    nav,
                    sessionHome = { _, _, done -> GhostButton("Done", { done(missed) }) },
                )
            }
        }
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
    }

    @org.junit.Test
    fun endingWithAMissedTestShowsTheNote() {
        launchWithDone(true)
        compose.onNodeWithText("S08 End session").assertIsDisplayed()
        compose.onNodeWithText(MISSED_TEST_NOTE).assertIsDisplayed()
    }

    @org.junit.Test
    fun endingWithoutAMissedTestShowsNoNote() {
        launchWithDone(false)
        compose.onNodeWithText("S08 End session").assertIsDisplayed()
        compose.onNodeWithText(MISSED_TEST_NOTE).assertDoesNotExist()
    }

    @org.junit.Test
    fun backToHomeLeavesTheSessionGraphAndOpensParentHome() {
        compose.setContent {
            nav = rememberNavController()
            LearnmateTheme {
                LearnmateApp(StartGraph.Session, nav, endSession = { _, _, _, home, _ -> GhostButton("Home", home) })
            }
        }
        compose.runOnUiThread { nav.navigate(EndSession()) }
        compose.waitForIdle()
        compose.onNodeWithText("Home").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("S01 Parent home").assertIsDisplayed()
        assertTrue(nav.currentDestination!!.hasRoute<ParentHome>())
        assertTrue(
            nav.currentBackStack.value.none {
                it.destination.hasRoute<SessionGraph>() ||
                    it.destination.parent?.hasRoute<SessionGraph>() == true
            },
        )
    }
}
