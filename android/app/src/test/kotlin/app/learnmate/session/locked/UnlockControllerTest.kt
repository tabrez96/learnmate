package app.learnmate.session.locked

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.learnmate.data.api.ApiError
import app.learnmate.data.api.FakeLearnmateApi
import app.learnmate.data.db.CurrentSessionEntity
import app.learnmate.data.db.LearnmateDatabase
import app.learnmate.data.presence.OutboxScheduler
import app.learnmate.data.presence.PresenceRepository
import app.learnmate.data.session.OfflineEndRepository
import app.learnmate.data.session.SecretHasher
import app.learnmate.data.session.SessionRepository
import app.learnmate.data.settings.EndAttemptStore
import app.learnmate.data.settings.EndAttempts
import app.learnmate.data.settings.FallbackPasswordCache
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class UnlockControllerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var db: LearnmateDatabase
    private lateinit var attemptStore: EndAttemptStore
    private val api = FakeLearnmateApi()
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val at = Instant.parse("2026-01-01T10:00:00Z")
    private var unlockedCalls = 0

    @Before
    fun setUp() {
        db =
            Room
                .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), LearnmateDatabase::class.java)
                .allowMainThreadQueries()
                .build()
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

    private fun controller(): UnlockController {
        val scheduler = OutboxScheduler {}
        val presence = PresenceRepository(api, db.outboxDao(), db.sessionDao(), scheduler) { at }
        val fallback =
            FallbackPasswordCache(
                PreferenceDataStoreFactory.create(scope = scope, produceFile = { File(tmp.root, "settings.preferences_pb") }),
            )
        return UnlockController(
            7,
            presence,
            SessionRepository(api, db.sessionDao()),
            OfflineEndRepository(db, fallback, scheduler) { at },
            scope,
            onUnlocked = { unlockedCalls++ },
            now = { at },
            attempts = attemptStore,
        )
    }

    private suspend fun cache() =
        db.sessionDao().replaceCurrent(
            CurrentSessionEntity(
                id = 7,
                subjectId = 3,
                type = "revision",
                questionCount = 3,
                state = "locked",
                pinHash = SecretHasher.hash("4821"),
                pinVersion = 1,
                startedAt = "2026-01-01T09:30:00Z",
                updatedAtMs = 0,
            ),
        )

    private suspend fun UnlockController.until(check: (UnlockUiState) -> Boolean) =
        withTimeout(10_000) {
            while (!check(state.value)) delay(10)
        }

    private suspend fun UnlockController.enter(pin: String) {
        pin.forEach { type(it.digitToInt()) }
        until { !it.busy }
    }

    @Test
    fun `correct pin unlocks online`() =
        runBlocking {
            val c = controller()
            c.enter("4821")
            val (id, body) = api.events.single()
            assertEquals(7L, id)
            assertEquals("unlocked", body.type)
            assertEquals("4821", body.pin)
            assertEquals(1, unlockedCalls)
            assertEquals("", c.state.value.pad.digits)
        }

    @Test
    fun `wrong pin uses server counts and leaves the fallback fields alone`() =
        runBlocking {
            val stored = EndAttempts(fallbackWrong = 2, fallbackLockedUntil = at.plusSeconds(60))
            attemptStore.save(7, stored)
            val c = controller()
            api.failures["postEvent"] = ApiError.WrongPin(4, false)
            c.enter("1111")
            assertEquals(4, c.state.value.pad.triesLeft)
            assertTrue(c.state.value.pad.showWrong)
            assertEquals(0, unlockedCalls)
            val saved = attemptStore.load(7)
            assertEquals(4, saved.pinTriesLeft)
            assertEquals(2, saved.fallbackWrong)
            assertEquals(at.plusSeconds(60), saved.fallbackLockedUntil)
        }

    @Test
    fun `pin locked from server disables pad`() =
        runBlocking {
            val c = controller()
            api.failures["postEvent"] = ApiError.PinLocked(900, true)
            c.enter("1111")
            assertTrue(
                c.state.value.pad
                    .isLocked(at),
            )
            assertTrue(c.state.value.pad.fallbackAvailable)
            c.type(1)
            assertEquals("", c.state.value.pad.digits)
        }

    @Test
    fun `offline correct pin unlocks and queues unlocked with secret`() =
        runBlocking {
            cache()
            val c = controller()
            api.failures["postEvent"] = ApiError.Network("down")
            c.enter("4821")
            val row = db.outboxDao().pending().single()
            assertEquals("unlocked", row.type)
            assertEquals("4821", row.secret)
            assertEquals(1, unlockedCalls)
        }

    @Test
    fun `conflict falls back to cached pin`() =
        runBlocking {
            cache()
            val c = controller()
            api.failures["postEvent"] = ApiError.Conflict("not locked")
            c.enter("4821")
            assertEquals(
                "unlocked",
                db
                    .outboxDao()
                    .pending()
                    .single()
                    .type,
            )
            assertEquals(1, unlockedCalls)
        }

    @Test
    fun `offline wrong pin counts locally`() =
        runBlocking {
            cache()
            val c = controller()
            api.failures["postEvent"] = ApiError.Network("down")
            c.enter("1111")
            assertEquals(1, c.state.value.pad.wrongCount)
            assertEquals(0, unlockedCalls)
            assertTrue(db.outboxDao().pending().isEmpty())
            assertEquals(1, attemptStore.load(7).pinWrong)
        }

    @Test
    fun `offline check without a cached hash keeps the try budget`() =
        runBlocking {
            val c = controller()
            api.failures["postEvent"] = ApiError.Network("down")
            c.enter("1111")
            assertEquals(0, c.state.value.pad.wrongCount)
            assertEquals(5, c.state.value.pad.triesLeft)
            assertTrue(
                c.state.value.error!!
                    .startsWith("Can't reach the server"),
            )
            assertEquals(0, unlockedCalls)
        }

    @Test
    fun `server wrong keeps a local lockout and the stricter tries`() =
        runBlocking {
            attemptStore.save(7, EndAttempts(pinWrong = 4, pinTriesLeft = 1))
            val c = controller()
            c.load()
            c.until { !it.loading }
            api.failures["postEvent"] = ApiError.WrongPin(4, false)
            c.enter("1111")
            assertTrue(
                c.state.value.pad
                    .isLocked(at),
            )
            assertEquals(5, c.state.value.pad.wrongCount)
        }

    @Test
    fun `server wrong with fewer tries left than local wins`() =
        runBlocking {
            attemptStore.save(7, EndAttempts(pinWrong = 1, pinTriesLeft = 4))
            val c = controller()
            c.load()
            c.until { !it.loading }
            api.failures["postEvent"] = ApiError.WrongPin(1, false)
            c.enter("1111")
            assertEquals(1, c.state.value.pad.triesLeft)
        }

    @Test
    fun `fallback earned locally stays when the server has seen fewer tries`() =
        runBlocking {
            attemptStore.save(7, EndAttempts(pinWrong = 2, pinTriesLeft = 3))
            val c = controller()
            c.load()
            c.until { !it.loading }
            api.failures["postEvent"] = ApiError.WrongPin(4, false)
            c.enter("1111")
            assertEquals(3, c.state.value.pad.wrongCount)
            assertTrue(c.state.value.pad.fallbackAvailable)
        }

    @Test
    fun `other api errors show a message and clear the pad`() =
        runBlocking {
            val c = controller()
            api.failures["postEvent"] = ApiError.NotFound("gone")
            c.enter("4821")
            assertEquals("", c.state.value.pad.digits)
            assertEquals("gone", c.state.value.error)
        }

    @Test
    fun `load restores counts shared with S08`() =
        runBlocking {
            attemptStore.save(7, EndAttempts(pinWrong = 3, pinTriesLeft = 2))
            val c = controller()
            c.load()
            c.until { !it.loading }
            assertTrue(c.state.value.pad.fallbackAvailable)
            assertEquals(2, c.state.value.pad.triesLeft)
        }

    @Test
    fun `input ignored while loading`() =
        runBlocking {
            val gate = CompletableDeferred<Unit>()
            api.statusGate = gate
            val c = controller()
            c.load()
            c.until { it.loading }
            c.type(1)
            assertEquals("", c.state.value.pad.digits)
            gate.complete(Unit)
            c.until { !it.loading }
            assertEquals("", c.state.value.pad.digits)
        }

    @Test
    fun `delete removes the last digit`() =
        runBlocking {
            val c = controller()
            c.type(1)
            c.type(2)
            c.delete()
            assertEquals("1", c.state.value.pad.digits)
        }

    @Test
    fun `resend sets the notice and blocks a second one`() =
        runBlocking {
            val c = controller()
            c.resend()
            c.until { it.pinSent }
            assertFalse(c.state.value.canResend(at))
            assertNull(c.state.value.error)
        }

    @Test
    fun `resend too soon sets resendBlockedUntil`() =
        runBlocking {
            val c = controller()
            api.failures["resendPin"] = ApiError.TooSoon(42, "Wait a minute before sending again.")
            c.resend()
            c.until { it.error != null }
            assertEquals(at.plusSeconds(42), c.state.value.resendBlockedUntil)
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
        }
}
