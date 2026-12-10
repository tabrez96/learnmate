package app.learnmate.session.gradedtest

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.learnmate.data.api.ChallengeRequestDto
import app.learnmate.data.api.FakeLearnmateApi
import app.learnmate.data.api.TestAnswerRequestDto
import app.learnmate.data.api.httpError
import app.learnmate.data.api.testDto
import app.learnmate.data.assess.AssessRepository
import app.learnmate.data.assess.ChallengeKind
import app.learnmate.data.db.LearnmateDatabase
import app.learnmate.domain.questionLabel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class TestControllerTest {
    private lateinit var db: LearnmateDatabase
    private val api = FakeLearnmateApi()

    @Before
    fun setUp() {
        db =
            Room
                .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), LearnmateDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        api.test = testDto(id = 21, answers = listOf(null, null, null, null, null))
    }

    @After
    fun tearDown() = db.close()

    private suspend fun TestScope.loaded(cachedTestId: Long? = 21) =
        TestController(7, cachedTestId, AssessRepository(api, db.sessionDao()), this).also {
            it.load()
            settle { !it.state.value.loading }
        }

    /** Graded tests are cached in Room on a real thread, so the virtual clock alone does not settle them. */
    private fun TestScope.settle(done: () -> Boolean) {
        repeat(1000) {
            advanceUntilIdle()
            if (done()) return
            Thread.sleep(20)
        }
        fail("state did not settle in 20 s")
    }

    private fun TestScope.check(c: TestController) {
        c.check()
        settle { !c.state.value.busy }
    }

    @Test
    fun `resumes at the server's current question`() =
        runTest {
            api.test = testDto(currentIndex = 2, answers = listOf(1, 1, null, null, null))
            val s = loaded().state.value
            assertEquals("Question 3 of 5", questionLabel(s.index, s.test!!.total))
            assertTrue("test" in api.calls)
            assertFalse("createTest" in api.calls)
            assertFalse(s.loading)
        }

    @Test
    fun `creates the test when nothing is cached`() =
        runTest {
            val s = loaded(null).state.value
            assertTrue("createTest" in api.calls)
            assertFalse("test" in api.calls)
            assertEquals(0, s.index)
        }

    @Test
    fun `bonus loads the challenge and never creates the graded test`() =
        runTest {
            api.challenge = testDto(id = 30, kind = "bonus")
            val c =
                TestController(7, 21, AssessRepository(api, db.sessionDao()), this, ChallengeKind.BONUS)
                    .also {
                        it.load()
                        settle { !it.state.value.loading }
                    }
            assertTrue("createChallenge" in api.calls)
            assertFalse("createTest" in api.calls)
            assertFalse("test" in api.calls)
            assertEquals(
                "bonus",
                c.state.value.test
                    ?.kind,
            )
            assertEquals(listOf<Any>(ChallengeRequestDto("bonus")), api.bodies)
        }

    @Test
    fun `falls back to create when the cached test is gone`() =
        runTest {
            api.failures["test"] = httpError(404, """{"detail":"Gone"}""")
            val s = loaded().state.value
            assertTrue("createTest" in api.calls)
            assertNotNull(s.test)
            assertNull(s.error)
        }

    @Test
    fun `load error shows the message and retry works`() =
        runTest {
            api.failures["test"] = httpError(500, """{"detail":"Boom"}""")
            val c = loaded()
            assertEquals("Boom", c.state.value.error)
            assertNull(c.state.value.test)
            assertFalse(c.state.value.loading)
            api.failures.clear()
            c.load()
            settle { !c.state.value.loading }
            assertNull(c.state.value.error)
            assertNotNull(c.state.value.test)
        }

    @Test
    fun `network error on load is shown too`() =
        runTest {
            api.failures["test"] = IOException("down")
            assertNotNull(loaded().state.value.error)
        }

    @Test
    fun `finished test on load goes straight to the result`() =
        runTest {
            api.test = testDto(answers = listOf(1, 1)).copy(status = "done", currentIndex = 2)
            assertTrue(loaded().state.value.finished)
        }

    @Test
    fun `select then check shows feedback`() =
        runTest {
            val c = loaded()
            c.select(1)
            check(c)
            assertEquals(listOf<Any>(TestAnswerRequestDto(0, 1)), api.bodies)
            val s = c.state.value
            assertNotNull(s.feedback)
            assertEquals(1, s.selected)
            assertFalse(s.busy)
        }

    @Test
    fun `check without a pick does nothing`() =
        runTest {
            val c = loaded()
            check(c)
            assertFalse("answerTest" in api.calls)
        }

    @Test
    fun `a retried answer shows the stored pick`() =
        runTest {
            val stored = api.testAnswer
            api.testAnswer = stored.copy(test = stored.test.copy(questions = testDto(answers = listOf(3)).questions))
            val c = loaded()
            c.select(1)
            check(c)
            assertEquals(3, c.state.value.selected)
        }

    @Test
    fun `select is ignored after feedback`() =
        runTest {
            val c = loaded()
            c.select(1)
            check(c)
            c.select(2)
            assertEquals(1, c.state.value.selected)
        }

    @Test
    fun `answer failure shows the error and keeps the question`() =
        runTest {
            val c = loaded()
            c.select(1)
            api.failures["answerTest"] = httpError(500, """{"detail":"Boom"}""")
            check(c)
            assertEquals("Boom", c.state.value.error)
            assertNull(c.state.value.feedback)
            assertFalse(c.state.value.busy)
            c.dismissError()
            assertNull(c.state.value.error)
        }

    @Test
    fun `next moves to the next question and clears the pick`() =
        runTest {
            val c = loaded()
            c.select(1)
            check(c)
            c.next()
            val s = c.state.value
            assertEquals(1, s.index)
            assertNull(s.selected)
            assertNull(s.feedback)
            assertFalse(s.finished)
        }

    @Test
    fun `next without feedback does nothing`() =
        runTest {
            val c = loaded()
            c.next()
            assertEquals(0, c.state.value.index)
        }

    @Test
    fun `next after the last answer finishes`() =
        runTest {
            api.testAnswer = api.testAnswer.copy(finished = true)
            val c = loaded()
            c.select(1)
            check(c)
            assertFalse(c.state.value.finished)
            c.next()
            assertTrue(c.state.value.finished)
        }

    @Test
    fun `conflict re-syncs from the server`() =
        runTest {
            val c = loaded()
            c.select(1)
            api.failures["answerTest"] = httpError(409, """{"detail":"Answer the current question first"}""")
            api.test = testDto(currentIndex = 3, answers = listOf(1, 1, 1, null, null))
            check(c)
            val s = c.state.value
            assertEquals("Answer the current question first", s.error)
            assertEquals(3, s.index)
            assertNull(s.selected)
            assertFalse(s.busy)
            assertEquals(2, api.calls.count { it == "test" })
        }

    @Test
    fun `successful retry clears the earlier error`() =
        runTest {
            val c = loaded()
            c.select(1)
            api.failures["answerTest"] = httpError(500, """{"detail":"Boom"}""")
            check(c)
            assertEquals("Boom", c.state.value.error)
            api.failures.remove("answerTest")
            check(c)
            assertNull(c.state.value.error)
            assertNotNull(c.state.value.feedback)
        }

    @Test
    fun `next follows the server's current index`() =
        runTest {
            api.testAnswer =
                api.testAnswer.copy(test = testDto(currentIndex = 3, answers = listOf(1, 1, 1, null, null)))
            val c = loaded()
            c.select(1)
            check(c)
            c.next()
            assertEquals(3, c.state.value.index)
        }

    @Test
    fun `next finishes when a stored answer comes from a missed test`() =
        runTest {
            api.testAnswer =
                api.testAnswer.copy(
                    finished = false,
                    test = testDto(currentIndex = 1, answers = listOf(1, null, null)).copy(status = "missed"),
                )
            val c = loaded()
            c.select(1)
            check(c)
            c.next()
            assertTrue(c.state.value.finished)
        }

    @Test
    fun `conflict that reloads a missed test finishes`() =
        runTest {
            val c = loaded()
            c.select(1)
            api.failures["answerTest"] = httpError(409, """{"detail":"Session ended"}""")
            api.test = testDto(currentIndex = 1, answers = listOf(1, null, null)).copy(status = "missed")
            check(c)
            assertTrue(c.state.value.finished)
        }
}
