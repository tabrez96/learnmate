package app.learnmate.ui.handover

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.learnmate.data.api.FakeLearnmateApi
import app.learnmate.data.api.httpError
import app.learnmate.data.api.sessionDto
import app.learnmate.data.api.sessionWithPin
import app.learnmate.data.db.LearnmateDatabase
import app.learnmate.data.family.FamilyRepository
import app.learnmate.data.session.SessionRepository
import app.learnmate.data.settings.FallbackPasswordCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.ZoneOffset
import java.time.ZonedDateTime

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HandOverControllerTest {
    @get:Rule val tmp = TemporaryFolder()

    private val job: Job = SupervisorJob()
    private val api = FakeLearnmateApi()
    private val drafts = HandOverDrafts()
    private val at = ZonedDateTime.of(2026, 11, 16, 18, 35, 0, 0, ZoneOffset.UTC)
    private lateinit var db: LearnmateDatabase
    private lateinit var sessions: SessionRepository

    @Before
    fun setUp() {
        db =
            Room
                .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), LearnmateDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        sessions = SessionRepository(api, db.sessionDao())
        drafts.put(HandOverDraft(7, "4821", at, "Omar", "Science", "learn", 5, "Science notes"))
    }

    @After
    fun tearDown() {
        db.close()
        job.cancel()
    }

    private fun TestScope.controller(): HandOverController {
        val cache =
            FallbackPasswordCache(
                PreferenceDataStoreFactory.create(
                    scope = CoroutineScope(Dispatchers.IO + job),
                    produceFile = { File(tmp.root, "settings.preferences_pb") },
                ),
            )
        return HandOverController(drafts, sessions, FamilyRepository(api, cache), backgroundScope) { at }
    }

    /** Room writes on a real thread, so give the controller's real-time work a moment. */
    private suspend fun TestScope.settle(done: () -> Boolean) {
        runCurrent()
        withContext(Dispatchers.Default) { withTimeout(5_000) { while (!done()) delay(10) } }
    }

    private fun TestScope.loaded() = controller().also { it.load() }

    @Test
    fun loadFillsStateFromDraft() =
        runTest {
            val s = loaded().state.value
            assertEquals("4821", s.pin)
            assertEquals("Science", s.subjectName)
            assertEquals("Science notes", s.scopeLine)
            assertEquals("learn", s.type)
            assertEquals(at, s.pinMadeAt)
            assertFalse(s.loading)
        }

    @Test
    fun loadWithoutDraftIsMissing() =
        runTest {
            drafts.clear()
            assertTrue(loaded().state.value.missing)
        }

    @Test
    fun telegramDisconnectedIsReported() =
        runTest {
            val c = loaded()
            runCurrent()
            assertEquals(false, c.state.value.telegramConnected)
        }

    @Test
    fun telegramReadFailureStaysUnknown() =
        runTest {
            api.failures["family"] = httpError(500, "{}")
            val c = loaded()
            runCurrent()
            assertNull(c.state.value.telegramConnected)
        }

    @Test
    fun toggleHiddenFlips() =
        runTest {
            val c = loaded()
            c.toggleHidden()
            assertTrue(c.state.value.hidden)
            c.toggleHidden()
            assertFalse(c.state.value.hidden)
        }

    @Test
    fun confirmNewPinShowsNewPin() =
        runTest {
            api.withPin = sessionWithPin(pin = "9153", pinVersion = 2)
            val c = loaded()
            c.toggleHidden()
            c.askNewPin()
            assertTrue(c.state.value.confirmOpen)
            c.confirmNewPin()
            settle { !c.state.value.makingPin && c.state.value.newPinMade }
            val s = c.state.value
            assertEquals("9153", s.pin)
            assertFalse(s.confirmOpen)
            assertFalse(s.hidden)
            assertEquals("9153", drafts.peek()?.pin)
            assertTrue(sessions.checkPinOffline("9153"))
            assertFalse(sessions.checkPinOffline("4821"))
        }

    @Test
    fun dismissNewPinKeepsPin() =
        runTest {
            val c = loaded()
            c.askNewPin()
            c.dismissNewPin()
            runCurrent()
            assertFalse(c.state.value.confirmOpen)
            assertEquals("4821", c.state.value.pin)
            assertFalse(api.calls.contains("replacePin"))
        }

    @Test
    fun newPinFailureKeepsOldPin() =
        runTest {
            api.failures["replacePin"] = java.io.IOException("down")
            val c = loaded()
            c.confirmNewPin()
            settle { c.state.value.pinError != null }
            assertEquals(NEW_PIN_NETWORK_ERROR, c.state.value.pinError)
            assertEquals("4821", c.state.value.pin)
            assertFalse(c.state.value.makingPin)
        }

    @Test
    fun startClearsPinAndCallsBack() =
        runTest {
            api.session = sessionDto(state = "running")
            sessions.create(
                app.learnmate.data.api
                    .SessionRequestDto(3, "learn", emptyList(), emptyList(), 5),
            )
            val c = loaded()
            var started = 0
            c.start { started++ }
            settle { started > 0 }
            assertEquals(1, started)
            assertEquals("", c.state.value.pin)
            assertNull(drafts.peek())
            assertEquals("running", db.sessionDao().get()?.state)
            assertTrue(sessions.checkPinOffline("4821"))
        }

    @Test
    fun startFailureStaysWithError() =
        runTest {
            api.failures["startSession"] = httpError(409, """{"detail":"Session was cancelled"}""")
            val c = loaded()
            var started = 0
            c.start { started++ }
            settle { c.state.value.startError != null }
            assertEquals(0, started)
            assertEquals("4821", c.state.value.pin)
            assertFalse(c.state.value.starting)
            assertNotNull(drafts.peek())
        }

    @Test
    fun lostStartReplyThatStartedTheSessionStillHandsOver() =
        runTest {
            api.session = sessionDto(id = 7, state = "running")
            api.failures["startSession"] = java.io.IOException("lost")
            val c = loaded()
            var started = 0
            c.start { started++ }
            settle { started > 0 }
            assertEquals(1, started)
            assertEquals("", c.state.value.pin)
            assertNull(drafts.peek())
        }

    @Test
    fun conflictWhileSessionStillSetUpShowsError() =
        runTest {
            api.session = sessionDto(id = 7, state = "set_up")
            api.failures["startSession"] = httpError(409, """{"detail":"Session was cancelled"}""")
            val c = loaded()
            var started = 0
            c.start { started++ }
            settle { c.state.value.startError != null }
            assertEquals(0, started)
            assertEquals("4821", c.state.value.pin)
        }

    @Test
    fun leaveIsBlockedWhileStarting() =
        runTest {
            val c = loaded()
            c.start {}
            var left = 0
            c.leave { left++ }
            assertEquals(0, left)
            assertNotNull(drafts.peek())
        }

    @Test
    fun leaveClearsDraft() =
        runTest {
            var left = 0
            loaded().leave { left++ }
            assertEquals(1, left)
            assertNull(drafts.peek())
        }

    @Test
    fun replacementAfterLeavingDoesNotRestoreDraft() =
        runTest {
            api.withPin = sessionWithPin(pin = "9153", pinVersion = 2)
            val c = loaded()
            c.confirmNewPin()
            c.leave {}
            settle { !c.state.value.makingPin }
            assertNull(drafts.peek())
        }

    @Test
    fun recreatedControllerPicksUpReplacedPin() =
        runTest {
            api.withPin = sessionWithPin(pin = "9153", pinVersion = 2)
            val first = loaded()
            first.confirmNewPin()
            val second = loaded()
            settle { second.state.value.pin == "9153" }
            assertEquals("9153", second.state.value.pin)
        }

    @Test
    fun hiddenChoiceIsReportedAndRestored() =
        runTest {
            var saved = false
            val c = loaded()
            c.toggleHidden()
            assertTrue(c.state.value.hidden)
            val restored =
                HandOverController(
                    drafts,
                    sessions,
                    FamilyRepository(
                        api,
                        FallbackPasswordCache(
                            PreferenceDataStoreFactory.create(
                                scope =
                                    CoroutineScope(Dispatchers.IO + job),
                                produceFile = { File(tmp.root, "other.preferences_pb") },
                            ),
                        ),
                    ),
                    backgroundScope,
                    { at },
                    initialHidden = true,
                    onHiddenChange = {
                        saved =
                            it
                    },
                )
            restored.load()
            assertTrue(restored.state.value.hidden)
            restored.toggleHidden()
            assertFalse(saved)
        }

    @Test
    fun discardClearsDraft() =
        runTest {
            loaded().discard()
            assertNull(drafts.peek())
        }
}
