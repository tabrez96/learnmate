package app.learnmate.session.end

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.learnmate.data.api.ApiError
import app.learnmate.data.api.FakeLearnmateApi
import app.learnmate.data.api.SessionDto
import app.learnmate.data.api.sessionDto
import app.learnmate.data.db.CurrentSessionEntity
import app.learnmate.data.db.LearnmateDatabase
import app.learnmate.data.session.OfflineEndRepository
import app.learnmate.data.session.SecretHasher
import app.learnmate.data.session.SessionRepository
import app.learnmate.data.settings.EndAttemptStore
import app.learnmate.data.settings.FallbackPasswordCache
import app.learnmate.domain.Grade
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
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
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
class EndSessionControllerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var db: LearnmateDatabase
    private lateinit var fallback: FallbackPasswordCache
    private lateinit var attemptStore: EndAttemptStore
    private val api = FakeLearnmateApi()
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val at = Instant.parse("2026-01-01T10:00:00Z")

    @Before
    fun setUp() {
        db =
            Room
                .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), LearnmateDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        fallback =
            FallbackPasswordCache(
                PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(tmp.root, "settings.preferences_pb") }),
            )
        attemptStore =
            EndAttemptStore(
                PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(tmp.root, "attempts.preferences_pb") }),
            )
    }

    @After
    fun tearDown() {
        db.close()
        scope.cancel()
    }

    private fun controller(
        testMissed: Boolean = false,
        name: String? = "Omar",
        store: EndAttemptStore = attemptStore,
    ): EndSessionController {
        val sessions = SessionRepository(api, db.sessionDao())
        val offline = OfflineEndRepository(db, fallback, {}, { at })
        return EndSessionController(
            7,
            testMissed,
            sessions,
            offline,
            { db.sessionDao().get() },
            { name },
            scope,
            ZoneOffset.UTC,
            { at },
            attempts = store,
        )
    }

    private suspend fun cache() =
        db.sessionDao().replaceCurrent(
            CurrentSessionEntity(
                id = 7,
                subjectId = 3,
                type = "revision",
                questionCount = 3,
                state = "active",
                pinHash = SecretHasher.hash("4821"),
                pinVersion = 1,
                startedAt = "2026-01-01T09:30:00Z",
                updatedAtMs = 0,
            ),
        )

    private suspend fun EndSessionController.until(check: (EndSessionUiState) -> Boolean) =
        withTimeout(10_000) {
            while (!check(state.value)) delay(10)
        }

    private suspend fun EndSessionController.enter(pin: String) {
        pin.forEach { type(it.digitToInt()) }
        until { !it.busy }
    }

    @Test
    fun `fourth digit ends the session and shows the summary`() =
        runBlocking {
            val c = controller()
            c.enter("4821")
            val s = c.state.value
            assertEquals(EndMode.Ended, s.mode)
            assertEquals(20, s.summary?.studiedMin)
            assertTrue(s.summary!!.synced)
            assertEquals(
                "4821",
                api.endBodies
                    .single()
                    .second.pin,
            )
            assertEquals("", s.pad.digits)
        }

    @Test
    fun `wrong PIN from the server clears the dots and counts down tries`() =
        runBlocking {
            val c = controller()
            api.failures["endSession"] = ApiError.WrongPin(4, false)
            c.enter("1111")
            val s = c.state.value
            assertEquals(EndMode.Pin, s.mode)
            assertEquals("", s.pad.digits)
            assertTrue(s.pad.showWrong)
            assertEquals(4, s.pad.triesLeft)
            assertFalse(s.pad.fallbackAvailable)
        }

    @Test
    fun `server lockout locks the pad and ignores digits`() =
        runBlocking {
            val c = controller()
            api.failures["endSession"] = ApiError.PinLocked(900, true)
            c.enter("1111")
            assertTrue(
                c.state.value.pad
                    .isLocked(at),
            )
            assertTrue(c.state.value.pad.fallbackAvailable)
            api.failures.clear()
            c.enter("4821")
            assertEquals("", c.state.value.pad.digits)
            assertEquals(1, api.calls.count { it == "endSession" })
        }

    @Test
    fun `network failure with the right cached PIN ends offline and queues the end`() =
        runBlocking {
            cache()
            val c = controller(testMissed = true)
            api.failures["endSession"] = ApiError.Network("down")
            c.enter("4821")
            val s = c.state.value
            assertEquals(EndMode.Ended, s.mode)
            assertFalse(s.summary!!.synced)
            assertNull(s.summary!!.points)
            assertEquals(30, s.summary!!.studiedMin)
            assertEquals(Grade.Missed, s.summary!!.grade)
            val row = db.outboxDao().pending().single()
            assertEquals("end_pin", row.type)
            assertEquals("ended", db.sessionDao().get()!!.state)
        }

    @Test
    fun `network failure with a wrong PIN counts locally and locks after 5`() =
        runBlocking {
            cache()
            val c = controller()
            api.failures["endSession"] = ApiError.Network("down")
            repeat(3) { c.enter("1111") }
            assertTrue(c.state.value.pad.fallbackAvailable)
            assertFalse(
                c.state.value.pad
                    .isLocked(at),
            )
            repeat(2) { c.enter("1111") }
            assertTrue(
                c.state.value.pad
                    .isLocked(at),
            )
            assertEquals(EndMode.Pin, c.state.value.mode)
            assertTrue(db.outboxDao().pending().isEmpty())
        }

    @Test
    fun `resend shows the PIN-sent notice and blocks a second resend for a minute`() =
        runBlocking {
            val c = controller()
            c.resend()
            c.until { it.pinSent }
            assertEquals(Instant.parse("2026-01-01T10:05:00Z"), c.state.value.resendBlockedUntil)
            assertFalse(c.state.value.canResend(at))
            c.resend()
            delay(100)
            assertEquals(1, api.calls.count { it == "resendPin" })
        }

    @Test
    fun `resend too soon shows the server message`() =
        runBlocking {
            val c = controller()
            api.failures["resendPin"] = ApiError.TooSoon(42, "Wait a minute before sending again.")
            c.resend()
            c.until { it.error != null }
            assertEquals("Wait a minute before sending again.", c.state.value.error)
            assertFalse(c.state.value.canResend(at))
            assertFalse(c.state.value.pinSent)
        }

    @Test
    fun `resend offline explains it can't reach the server`() =
        runBlocking {
            val c = controller()
            api.failures["resendPin"] = ApiError.Network("down")
            c.resend()
            c.until { it.error != null }
            assertTrue(
                c.state.value.error!!
                    .startsWith("Can't reach the server"),
            )
            assertTrue(c.state.value.canResend(at))
        }

    @Test
    fun `fallback is only reachable after the fallback link is available`() =
        runBlocking {
            val c = controller()
            c.openFallback()
            assertEquals(EndMode.Pin, c.state.value.mode)
            api.failures["endSession"] = ApiError.WrongPin(2, true)
            c.enter("1111")
            c.openFallback()
            assertEquals(EndMode.Fallback, c.state.value.mode)
            c.password("secret")
            c.backToPad()
            assertEquals(EndMode.Pin, c.state.value.mode)
            assertEquals("", c.state.value.password)
        }

    private suspend fun EndSessionController.forceEndWith(password: String) {
        password(password)
        forceEnd()
        until { !it.busy }
    }

    private suspend fun EndSessionController.toFallback() {
        api.failures["endSession"] = ApiError.WrongPin(2, true)
        enter("1111")
        openFallback()
    }

    @Test
    fun `wrong fallback password shows tries left from the server`() =
        runBlocking {
            val c = controller()
            c.toFallback()
            api.failures["forceEnd"] = ApiError.WrongPin(2, false)
            c.forceEndWith("nope")
            val s = c.state.value
            assertEquals(2, s.fallbackTriesLeft)
            assertEquals("", s.password)
            assertEquals(
                "That's not the fallback password. 2 tries left before it locks for 1 hour.",
                s.fallbackNotice(at),
            )
        }

    @Test
    fun `fallback locked by the server disables force end`() =
        runBlocking {
            val c = controller()
            c.toFallback()
            api.failures["forceEnd"] = ApiError.PinLocked(3600, false)
            c.forceEndWith("nope")
            assertTrue(c.state.value.fallbackLocked(at))
            assertTrue(
                c.state.value
                    .fallbackNotice(at)!!
                    .contains("locked for 60:00"),
            )
            api.failures.clear()
            c.forceEndWith("right")
            assertEquals(EndMode.Fallback, c.state.value.mode)
            assertEquals(1, api.calls.count { it == "forceEnd" })
        }

    @Test
    fun `force end online sends the password and ends`() =
        runBlocking {
            val c = controller()
            c.toFallback()
            c.forceEndWith("right")
            assertEquals(EndMode.Ended, c.state.value.mode)
            assertEquals(
                "right",
                api.forceEndBodies
                    .single()
                    .second.password,
            )
        }

    @Test
    fun `force end offline with the cached password ends as force-ended`() =
        runBlocking {
            cache()
            fallback.store("right")
            val c = controller()
            c.toFallback()
            api.failures["forceEnd"] = ApiError.Network("down")
            c.forceEndWith("right")
            val s = c.state.value
            assertEquals(EndMode.Ended, s.mode)
            assertTrue(s.summary!!.forceEnded)
            assertEquals(
                "Force-ended with the fallback password",
                s.summary!!
                    .timeline
                    .last()
                    .label,
            )
            assertEquals(
                "end_fallback",
                db
                    .outboxDao()
                    .pending()
                    .single()
                    .type,
            )
            assertEquals("force_ended", db.sessionDao().get()!!.state)
        }

    @Test
    fun `three wrong fallback passwords offline lock it for an hour`() =
        runBlocking {
            cache()
            fallback.store("right")
            val c = controller()
            c.toFallback()
            api.failures["forceEnd"] = ApiError.Network("down")
            c.forceEndWith("nope")
            assertEquals(2, c.state.value.fallbackTriesLeft)
            c.forceEndWith("nope")
            assertEquals(1, c.state.value.fallbackTriesLeft)
            c.forceEndWith("nope")
            assertEquals(at.plusSeconds(3600), c.state.value.fallbackLockedUntil)
            assertFalse(c.state.value.fallbackLocked(at.plusSeconds(3600)))
            assertTrue(c.state.value.fallbackLocked(at))
            assertEquals(EndMode.Fallback, c.state.value.mode)
        }

    @Test
    fun `load restores the pad from the server`() =
        runBlocking {
            api.session = sessionDto().copy(wrongPins = 7, fallbackAvailable = true, pinLockedUntil = "2026-01-01T10:10:00")
            val c = controller()
            c.load()
            c.until { it.childName.isNotEmpty() }
            val pad = c.state.value.pad
            assertEquals(3, pad.triesLeft)
            assertTrue(pad.fallbackAvailable)
            assertTrue(pad.isLocked(at))
            assertNotNull(pad.lockedUntil)
        }

    @Test
    fun `load with openFallback opens fallback when available`() =
        runBlocking {
            api.session = sessionDto().copy(wrongPins = 3, fallbackAvailable = true)
            val c = controller()
            c.load(openFallback = true)
            c.until { it.mode == EndMode.Fallback }
        }

    @Test
    fun `load with openFallback stays on pad when not available`() =
        runBlocking {
            val c = controller()
            c.load(openFallback = true)
            c.until { it.childName.isNotEmpty() }
            assertEquals(EndMode.Pin, c.state.value.mode)
        }

    @Test
    fun `load ignores another session and an unreachable server`() =
        runBlocking {
            api.session = sessionDto(id = 8).copy(wrongPins = 4)
            val c = controller(name = null)
            c.load()
            delay(200)
            assertEquals(0, c.state.value.pad.wrongCount)
            assertEquals("", c.state.value.childName)
            api.failures["currentSession"] = ApiError.Network("down")
            c.load()
            delay(200)
            assertEquals(0, c.state.value.pad.wrongCount)
        }

    @Test
    fun `input is ignored until load finishes`() =
        runBlocking {
            val gate = CompletableDeferred<Unit>()
            api.statusGate = gate
            api.session = sessionDto().copy(wrongPins = 1)
            val c = controller()
            c.load()
            c.until { it.loading }
            c.type(4)
            c.type(8)
            assertEquals("", c.state.value.pad.digits)
            gate.complete(Unit)
            c.until { !it.loading }
            assertEquals(1, c.state.value.pad.wrongCount)
            c.type(4)
            assertEquals("4", c.state.value.pad.digits)
        }

    @Test
    fun `an online load keeps the tries counted offline`() =
        runBlocking {
            cache()
            api.failures["endSession"] = ApiError.Network("down")
            val first = controller()
            repeat(4) { first.enter("1111") }
            api.session = sessionDto(id = 7).copy(wrongPins = 0)
            val second = controller()
            second.load()
            second.until { !it.loading }
            assertEquals(4, second.state.value.pad.wrongCount)
            assertEquals(1, second.state.value.pad.triesLeft)
        }

    @Test
    fun `a failed attempt write frees the pad`() =
        runBlocking {
            cache()
            api.failures["endSession"] = ApiError.Network("down")
            val failing =
                object : DataStore<Preferences> {
                    override val data: Flow<Preferences> = emptyFlow()

                    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                        throw IOException("disk full")
                }
            val c = controller(store = EndAttemptStore(failing))
            c.enter("1111")
            assertFalse(c.state.value.busy)
            assertEquals(1, c.state.value.pad.wrongCount)
        }

    @Test
    fun `online wrong passwords count toward the offline lock`() =
        runBlocking {
            cache()
            fallback.store("right")
            val c = controller()
            c.toFallback()
            api.failures["forceEnd"] = ApiError.WrongPin(1, false)
            c.forceEndWith("nope")
            api.failures["forceEnd"] = ApiError.Network("down")
            c.forceEndWith("nope")
            val s = c.state.value
            assertTrue(s.fallbackLocked(at))
            assertFalse(s.fallbackLockFromServer)
            assertFalse(s.fallbackNotice(at)!!.contains("Telegram"))
        }

    @Test
    fun `server fallback lock says Telegram was told`() =
        runBlocking {
            val c = controller()
            c.toFallback()
            api.failures["forceEnd"] = ApiError.PinLocked(3600, false)
            c.forceEndWith("nope")
            assertTrue(
                c.state.value
                    .fallbackNotice(at)!!
                    .contains("We told you on Telegram."),
            )
        }

    @Test
    fun `an offline PIN lock survives reopening the screen`() =
        runBlocking {
            cache()
            api.failures["endSession"] = ApiError.Network("down")
            val first = controller()
            repeat(5) { first.enter("1111") }
            assertTrue(
                first.state.value.pad
                    .isLocked(at),
            )
            api.failures["currentSession"] = ApiError.Network("down")
            val second = controller()
            second.load()
            second.until { it.childName.isNotEmpty() }
            assertTrue(
                second.state.value.pad
                    .isLocked(at),
            )
            assertTrue(second.state.value.pad.fallbackAvailable)
            second.type(4)
            assertEquals("", second.state.value.pad.digits)
        }

    @Test
    fun `an offline fallback lock survives reopening the screen`() =
        runBlocking {
            cache()
            fallback.store("right")
            val first = controller()
            first.toFallback()
            api.failures["forceEnd"] = ApiError.Network("down")
            repeat(3) { first.forceEndWith("nope") }
            api.failures["currentSession"] = ApiError.Network("down")
            val second = controller()
            second.load()
            second.until { it.childName.isNotEmpty() }
            assertTrue(second.state.value.fallbackLocked(at))
            assertFalse(second.state.value.fallbackLocked(at.plusSeconds(3600)))
        }

    @Test
    fun `an unexpired offline PIN lock still blocks typing after an online load`() =
        runBlocking {
            cache()
            api.failures["endSession"] = ApiError.Network("down")
            val first = controller()
            repeat(5) { first.enter("1111") }
            api.session = sessionDto(id = 7).copy(wrongPins = 0)
            val second = controller()
            second.load()
            second.until { it.childName.isNotEmpty() }
            assertTrue(
                second.state.value.pad
                    .isLocked(at),
            )
            second.type(4)
            assertEquals("", second.state.value.pad.digits)
        }

    @Test
    fun `a fallback link enabled by a server lock survives reopening offline`() =
        runBlocking {
            cache()
            api.failures["endSession"] = ApiError.PinLocked(900, true)
            val first = controller()
            first.enter("1111")
            assertTrue(first.state.value.pad.fallbackAvailable)
            assertEquals(0, first.state.value.pad.wrongCount)
            api.failures["currentSession"] = ApiError.Network("down")
            val second = controller()
            second.load()
            second.until { it.childName.isNotEmpty() }
            assertTrue(second.state.value.pad.fallbackAvailable)
        }
}
