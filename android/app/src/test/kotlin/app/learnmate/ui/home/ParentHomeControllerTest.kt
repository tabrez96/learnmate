package app.learnmate.ui.home

import app.learnmate.data.api.FakeLearnmateApi
import app.learnmate.data.api.httpError
import app.learnmate.data.home.HomeRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ParentHomeControllerTest {
    private val api = FakeLearnmateApi().apply { home = sampleHome() }

    private fun TestScope.controller() = ParentHomeController(HomeRepository(api), backgroundScope)

    @Test
    fun loadSuccessFillsHome() =
        runTest {
            val c = controller()
            c.load()
            runCurrent()
            assertFalse(c.state.value.loading)
            assertNotNull(c.state.value.home)
            assertFalse(c.state.value.loadFailed)
        }

    @Test
    fun loadFailureSetsLoadFailed() =
        runTest {
            api.failures["home"] = httpError(500, "{}")
            val c = controller()
            c.load()
            runCurrent()
            assertTrue(c.state.value.loadFailed)
            assertNull(c.state.value.home)
            assertFalse(c.state.value.loading)
        }

    @Test
    fun retryAfterLoadFailureReloads() =
        runTest {
            api.failures["home"] = httpError(500, "{}")
            val c = controller()
            c.load()
            runCurrent()
            api.failures.clear()
            c.retry()
            runCurrent()
            assertNotNull(c.state.value.home)
            assertFalse(c.state.value.loadFailed)
        }

    @Test
    fun showAllFetchesFifty() =
        runTest {
            val c = controller()
            c.load()
            runCurrent()
            c.showAll()
            runCurrent()
            assertEquals(listOf(50), api.recentLimits)
            assertEquals(api.recentTests, c.state.value.allResults)
            assertEquals(api.recentTests, c.state.value.rows)
            assertFalse(c.state.value.allLoading)
        }

    @Test
    fun showAllFailureSetsAllFailed() =
        runTest {
            val c = controller()
            c.load()
            runCurrent()
            api.failures["recentTests"] = httpError(500, "{}")
            c.showAll()
            runCurrent()
            assertTrue(c.state.value.allFailed)
            assertFalse(c.state.value.allLoading)
            assertNotNull(c.state.value.home)
        }

    @Test
    fun retryAfterShowAllFailureCallsShowAllAgain() =
        runTest {
            val c = controller()
            c.load()
            runCurrent()
            api.failures["recentTests"] = httpError(500, "{}")
            c.showAll()
            runCurrent()
            api.failures.clear()
            c.retry()
            runCurrent()
            assertFalse(c.state.value.allFailed)
            assertNotNull(c.state.value.allResults)
            assertEquals(1, api.calls.count { it == "home" })
        }

    @Test
    fun showAllIgnoredBeforeHomeLoaded() =
        runTest {
            val c = controller()
            c.showAll()
            runCurrent()
            assertTrue(api.recentLimits.isEmpty())
        }
}
