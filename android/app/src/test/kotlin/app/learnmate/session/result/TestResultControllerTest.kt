package app.learnmate.session.result

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.learnmate.data.api.FakeLearnmateApi
import app.learnmate.data.api.httpError
import app.learnmate.data.api.planDto
import app.learnmate.data.api.progressDto
import app.learnmate.data.assess.AssessRepository
import app.learnmate.data.db.LearnmateDatabase
import app.learnmate.data.family.FamilyRepository
import app.learnmate.data.plan.PlanRepository
import app.learnmate.data.settings.FallbackPasswordCache
import app.learnmate.ui.result.doneTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class TestResultControllerTest {
    private lateinit var db: LearnmateDatabase
    private val api = FakeLearnmateApi()
    private val job: Job = SupervisorJob()

    @get:Rule val tmp = TemporaryFolder()

    private val cache by lazy {
        FallbackPasswordCache(
            PreferenceDataStoreFactory.create(
                scope = CoroutineScope(Dispatchers.IO + job),
                produceFile = { File(tmp.root, "settings.preferences_pb") },
            ),
        )
    }

    @Before
    fun setUp() {
        db =
            Room
                .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), LearnmateDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        api.test = doneTest()
        api.plan = planDto().copy(topic = "Photosynthesis")
        api.progress = progressDto().copy(badges = listOf("first_session", "streak_3"))
    }

    @After
    fun tearDown() {
        db.close()
        job.cancel()
    }

    private fun TestScope.controller(
        testId: Long? = 21,
        badgesBefore: List<String>? = listOf("first_session"),
        bonusTestId: Long? = null,
    ) = TestResultController(
        sessionId = 7,
        testId = testId,
        badgesBefore = badgesBefore,
        bonusTestId = bonusTestId,
        assess = AssessRepository(api, db.sessionDao()),
        plans = PlanRepository(api),
        family = FamilyRepository(api, cache),
        scope = backgroundScope,
        pollMillis = 10,
    )

    @Test
    fun `loads the test, topic, name and progress`() =
        runTest {
            val c = controller().also { it.load() }
            runCurrent()
            val s = c.state.value
            assertFalse(s.loading)
            assertEquals(80, s.result?.scorePct)
            assertEquals("Photosynthesis", s.topic)
            assertEquals("Sam", s.childName)
            assertEquals(120, s.progress?.points)
        }

    @Test
    fun `the new badge is the first one not seen before the test`() =
        runTest {
            val c = controller().also { it.load() }
            runCurrent()
            assertEquals("streak_3", c.state.value.newBadge)
        }

    @Test
    fun `no badge snapshot means no badge card`() =
        runTest {
            val c = controller(badgesBefore = null).also { it.load() }
            runCurrent()
            assertNull(c.state.value.newBadge)
        }

    @Test
    fun `wrong lists only wrong answers and a perfect test has none`() =
        runTest {
            val c = controller().also { it.load() }
            runCurrent()
            assertEquals(
                listOf(0),
                c.state.value.wrong
                    .map { it.position },
            )
            api.test = doneTest(wrongCount = 0)
            c.load()
            runCurrent()
            assertTrue(
                c.state.value.wrong
                    .isEmpty(),
            )
        }

    @Test
    fun `creates the test when none is cached`() =
        runTest {
            controller(testId = null).also { it.load() }
            runCurrent()
            assertTrue("createTest" in api.calls)
        }

    @Test
    fun `load error shows the message`() =
        runTest {
            api.failures["test"] = httpError(500, """{"detail":"Boom"}""")
            val c = controller().also { it.load() }
            runCurrent()
            assertEquals("Boom", c.state.value.error)
            assertNull(c.state.value.test)
            assertFalse(c.state.value.loading)
        }

    @Test
    fun `polls while the grade is retrying and stops once sent`() =
        runTest {
            api.test = doneTest(delivery = "retrying")
            val c = controller().also { it.load() }
            runCurrent()
            assertEquals(
                "retrying",
                c.state.value.result
                    ?.gradeDelivery,
            )
            api.test = doneTest(delivery = "sent")
            advanceTimeBy(11)
            runCurrent()
            assertEquals(
                "sent",
                c.state.value.result
                    ?.gradeDelivery,
            )
            val calls = api.calls.count { it == "test" }
            advanceTimeBy(100)
            runCurrent()
            assertEquals(calls, api.calls.count { it == "test" })
        }

    @Test
    fun `a failed poll keeps the last status`() =
        runTest {
            api.test = doneTest(delivery = "pending")
            val c = controller().also { it.load() }
            runCurrent()
            api.failures["test"] = httpError(500, """{"detail":"Boom"}""")
            advanceTimeBy(25)
            runCurrent()
            assertEquals(
                "pending",
                c.state.value.result
                    ?.gradeDelivery,
            )
            assertNull(c.state.value.error)
        }

    @Test
    fun `a plan failure keeps the result and the other extras`() =
        runTest {
            api.failures["plan"] = httpError(500, """{"detail":"Boom"}""")
            val c = controller().also { it.load() }
            runCurrent()
            val s = c.state.value
            assertNull(s.topic)
            assertNull(s.error)
            assertNotNull(s.result)
            assertEquals("Sam", s.childName)
            assertEquals(120, s.progress?.points)
        }

    @Test
    fun `a progress failure keeps the result`() =
        runTest {
            api.failures["progress"] = httpError(500, """{"detail":"Boom"}""")
            val c = controller().also { it.load() }
            runCurrent()
            val s = c.state.value
            assertNull(s.progress)
            assertNull(s.newBadge)
            assertNull(s.error)
            assertNotNull(s.result)
        }

    @Test
    fun `a done bonus shows its points and leaves the grade alone`() =
        runTest {
            val bonus = doneTest(kind = "bonus", wrongCount = 0).copy(id = 30, pointsSoFar = 30, result = null)
            api.tests[30] = bonus
            val before = controller().also { it.load() }
            runCurrent()
            val after = controller(bonusTestId = 30).also { it.load() }
            runCurrent()
            val s = after.state.value
            assertTrue(s.bonusDone)
            assertEquals(30, s.bonus?.pointsSoFar)
            assertEquals(80, s.result?.scorePct)
            assertEquals(before.state.value.result, s.result)
            assertFalse(before.state.value.bonusDone)
        }
}
