package app.learnmate

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import app.learnmate.ui.LearnmateApp
import app.learnmate.ui.endsession.EndSessionRoute
import app.learnmate.ui.firstrun.FirstRunRoute
import app.learnmate.ui.gradedtest.TestRoute
import app.learnmate.ui.handover.HandOverRoute
import app.learnmate.ui.home.ParentHomeRoute
import app.learnmate.ui.locked.SessionLockRoute
import app.learnmate.ui.material.TodaysMaterialRoute
import app.learnmate.ui.mentor.MentorRoute
import app.learnmate.ui.navigation.StartGraph
import app.learnmate.ui.navigation.resolveStartGraph
import app.learnmate.ui.result.TestResultRoute
import app.learnmate.ui.sessionhome.SessionHomeRoute
import app.learnmate.ui.settings.SettingsRoute
import app.learnmate.ui.theme.LearnmateTheme
import kotlinx.coroutines.flow.first

class MainActivity : ComponentActivity() {
    override fun onUserInteraction() {
        super.onUserInteraction()
        (application as LearnmateApplication).container.userActivity.tryEmit(Unit)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as LearnmateApplication).container
        setContent {
            // null until DataStore has been read, so a stored choice never flashes the wrong mode
            val appearance by container.appearanceRepository.appearance.collectAsState(initial = null)
            // null until Room has been read, so the parent graph never flashes before a running session
            val startGraph by produceState<StartGraph?>(initialValue = null) {
                value = resolveStartGraph(container.sessionRepository.current.first()) { container.familyRepository.get() }
            }
            val mode = appearance
            val start = startGraph
            if (mode != null && start != null) {
                LearnmateTheme(darkTheme = mode.isDark(isSystemInDarkTheme())) {
                    LearnmateApp(start, firstRun = { done, settings -> FirstRunRoute(container, done, settings) }, parentHome = {
                        start,
                        settings,
                        ->
                        ParentHomeRoute(container, start, settings)
                    }, todaysMaterial = {
                        back,
                        cont,
                        ->
                        TodaysMaterialRoute(container, back, cont)
                    }, handOver = {
                        back,
                        started,
                        ->
                        HandOverRoute(container, back, started)
                    }, settings = { back ->
                        SettingsRoute(container, back)
                    }, sessionHome = {
                        lesson,
                        test,
                        done,
                        ->
                        SessionHomeRoute(container, lesson, test, done)
                    }, mentor = {
                        back,
                        test,
                        ->
                        MentorRoute(container, back, test)
                    }, test = { finished ->
                        TestRoute(container, finished)
                    }, testResult = { finish, bonus ->
                        TestResultRoute(container, finish, bonus)
                    }, bonusTest = { finished, cancel ->
                        TestRoute(container, finished, bonus = true, onCancel = cancel)
                    }, endSession = { missed, fallback, keep, home, settings ->
                        EndSessionRoute(container, missed, fallback, keep, home, settings)
                    }, sessionLock = { enabled, end, fallback, content ->
                        SessionLockRoute(container, enabled, end, fallback, content)
                    }, testMissed = { container.testMissed.value })
                }
            }
        }
    }
}
