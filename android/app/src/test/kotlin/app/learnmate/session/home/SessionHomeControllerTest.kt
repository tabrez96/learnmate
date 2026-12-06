package app.learnmate.session.home

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.learnmate.data.api.FakeLearnmateApi
import app.learnmate.data.api.PlanStepDto
import app.learnmate.data.api.TestAnswerDto
import app.learnmate.data.api.httpError
import app.learnmate.data.api.planDto
import app.learnmate.data.api.testDto
import app.learnmate.data.assess.AssessRepository
import app.learnmate.data.assess.ChallengeKind
import app.learnmate.data.db.LearnmateDatabase
import app.learnmate.data.plan.PlanRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SessionHomeControllerTest {
    private lateinit var db: LearnmateDatabase
    private val api = FakeLearnmateApi()

    @Before
    fun setUp() {
        db =
            Room
                .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), LearnmateDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        api.plan = warmupPlan(done = false)
    }

    @After
    fun tearDown() = db.close()

    private fun warmupPlan(done: Boolean) =
        planDto().copy(
            currentStep = if (done) "lesson" else "warmup",
            steps =
                listOf(
                    PlanStepDto("warmup", "warmup", if (done) "done" else "pending", 3, points = if (done) 30 else 0),
                    PlanStepDto("lesson", "lesson", "pending"),
                    PlanStepDto("test", "daily", "pending", 5),
                ),
        )

    private fun TestScope.controller(name: String? = "Omar") =
        SessionHomeController(7, PlanRepository(api), AssessRepository(api, db.sessionDao()), { name }, this)

    private suspend fun TestScope.loaded(name: String? = "Omar") =
        controller(name).also {
            it.load()
            advanceUntilIdle()
        }

    private fun answer(
        index: Int,
        finished: Boolean,
        points: Int,
    ) = TestAnswerDto(
        true,
        1,
        "Because.",
        null,
        points,
        finished,
        testDto(id = 40, kind = "warmup", currentIndex = index + 1, answers = listOf(null, null, null)).copy(pointsSoFar = points),
    )

    @Test
    fun `load fills plan, progress and name`() =
        runTest {
            val c = loaded()
            val s = c.state.value
            assertFalse(s.loading)
            assertEquals("Omar", s.childName)
            assertEquals("warmup", s.plan?.currentStep)
            assertEquals(120, s.progress?.points)
            assertNull(s.error)
        }

    @Test
    fun `load without a name or with an error`() =
        runTest {
            assertEquals("", loaded(null).state.value.childName)
            api.failures["plan"] = httpError(500, """{"detail":"Boom"}""")
            val c = loaded()
            assertEquals("Boom", c.state.value.error)
            assertFalse(c.state.value.loading)
            assertNull(c.state.value.plan)
        }

    @Test
    fun `warmup flow awards points and refreshes`() =
        runTest {
            api.challenge = testDto(id = 40, kind = "warmup", answers = listOf(null, null, null))
            val c = loaded()
            c.startWarmUp()
            advanceUntilIdle()
            val quiz = c.state.value.quiz
            assertNotNull(quiz)
            assertEquals(ChallengeKind.WARMUP, quiz!!.kind)
            assertFalse(c.state.value.starting)
            repeat(3) { i ->
                c.select(1)
                api.testAnswer = answer(i, finished = i == 2, points = 10 * (i + 1))
                if (i == 2) {
                    api.plan = warmupPlan(done = true)
                    api.progress = api.progress.copy(points = 150)
                }
                c.check()
                advanceUntilIdle()
                assertEquals(
                    10 * (i + 1),
                    c.state.value.quiz!!
                        .feedback!!
                        .pointsSoFar,
                )
                c.next()
                advanceUntilIdle()
            }
            val s = c.state.value
            assertNull(s.quiz)
            assertEquals(2, api.calls.count { it == "plan" })
            assertEquals(2, api.calls.count { it == "progress" })
            assertEquals("done", s.plan!!.steps[0].status)
            assertEquals(30, s.plan!!.steps[0].points)
            assertEquals(150, s.progress!!.points)
            assertNull(s.challengeResult)
            assertFalse(api.calls.contains("patchPlanStep"))
        }

    @Test
    fun `challenge sets the result and refreshes progress`() =
        runTest {
            api.challenge = testDto(id = 30, kind = "challenge", answers = listOf(null))
            val c = loaded()
            c.startChallenge()
            advanceUntilIdle()
            c.select(1)
            api.testAnswer = answer(0, finished = true, points = 10)
            api.progress = api.progress.copy(points = 130)
            c.check()
            advanceUntilIdle()
            c.next()
            advanceUntilIdle()
            assertEquals(10, c.state.value.challengeResult)
            assertNull(c.state.value.quiz)
            assertEquals(
                130,
                c.state.value.progress!!
                    .points,
            )
            val created = api.calls.count { it == "createChallenge" }
            c.startChallenge()
            advanceUntilIdle()
            assertEquals(created, api.calls.count { it == "createChallenge" })
        }

    @Test
    fun `challenge already done shows its result without a quiz`() =
        runTest {
            api.challenge = testDto(id = 30, kind = "challenge").copy(status = "done", pointsSoFar = 0)
            val c = loaded()
            c.startChallenge()
            advanceUntilIdle()
            assertNull(c.state.value.quiz)
            assertEquals(0, c.state.value.challengeResult)
        }

    @Test
    fun `warmup without material skips the step`() =
        runTest {
            api.failures["createChallenge"] = httpError(422, """{"detail":"No material to ask about"}""")
            val c = loaded()
            api.plan = warmupPlan(done = true)
            c.startWarmUp()
            advanceUntilIdle()
            assertEquals(listOf("warmup"), api.stepKeys)
            assertEquals("No material to ask about", c.state.value.error)
            assertEquals(
                "lesson",
                c.state.value.plan!!
                    .currentStep,
            )
            assertFalse(c.state.value.starting)
            c.dismissError()
            assertNull(c.state.value.error)
        }

    @Test
    fun `warmup conflict just refreshes and other errors show a message`() =
        runTest {
            api.failures["createChallenge"] = httpError(409, """{"detail":"Already done"}""")
            val c = loaded()
            c.startWarmUp()
            advanceUntilIdle()
            assertNull(c.state.value.error)
            assertEquals(2, api.calls.count { it == "plan" })
            api.failures["createChallenge"] = httpError(500, """{"detail":"Boom"}""")
            c.startChallenge()
            advanceUntilIdle()
            assertEquals("Boom", c.state.value.error)
        }

    @Test
    fun `reopen resumes at the current index and dismiss keeps the test`() =
        runTest {
            api.challenge = testDto(id = 40, kind = "warmup", currentIndex = 2, answers = listOf(1, 1, null))
            val c = loaded()
            c.startWarmUp()
            advanceUntilIdle()
            assertEquals(
                2,
                c.state.value.quiz!!
                    .index,
            )
            c.dismissQuiz()
            assertNull(c.state.value.quiz)
            c.startWarmUp()
            advanceUntilIdle()
            assertEquals(
                2,
                c.state.value.quiz!!
                    .index,
            )
        }

    @Test
    fun `check is ignored without a selection or after feedback`() =
        runTest {
            api.challenge = testDto(id = 40, kind = "warmup")
            val c = loaded()
            c.startWarmUp()
            advanceUntilIdle()
            c.check()
            advanceUntilIdle()
            assertEquals(0, api.calls.count { it == "answerTest" })
            c.select(1)
            c.check()
            c.check()
            advanceUntilIdle()
            assertEquals(1, api.calls.count { it == "answerTest" })
            c.select(2)
            assertEquals(
                1,
                c.state.value.quiz!!
                    .selected,
            )
        }

    @Test
    fun `answer failure shows the error and keeps the quiz`() =
        runTest {
            api.challenge = testDto(id = 40, kind = "warmup")
            val c = loaded()
            c.startWarmUp()
            advanceUntilIdle()
            c.select(1)
            api.failures["answerTest"] = httpError(500, """{"detail":"Boom"}""")
            c.check()
            advanceUntilIdle()
            assertEquals("Boom", c.state.value.error)
            assertFalse(
                c.state.value.quiz!!
                    .busy,
            )
            assertTrue(
                c.state.value.quiz!!
                    .feedback == null,
            )
        }

    @Test
    fun `final answer refreshes even when the quiz is dismissed first`() =
        runTest {
            api.challenge = testDto(id = 40, kind = "warmup", answers = listOf(null, null, null))
            val c = loaded()
            c.startWarmUp()
            advanceUntilIdle()
            c.select(1)
            api.testAnswer = answer(2, finished = true, points = 30)
            api.plan = warmupPlan(done = true)
            val gate = CompletableDeferred<Unit>()
            api.answerGate = gate
            c.check()
            advanceUntilIdle()
            c.dismissQuiz()
            gate.complete(Unit)
            advanceUntilIdle()
            assertNull(c.state.value.quiz)
            assertEquals(
                "done",
                c.state.value.plan!!
                    .steps[0]
                    .status,
            )
            assertEquals(2, api.calls.count { it == "plan" })
        }

    @Test
    fun `a retried answer on a done test finishes the quiz`() =
        runTest {
            api.challenge = testDto(id = 30, kind = "challenge", answers = listOf(null))
            val c = loaded()
            c.startChallenge()
            advanceUntilIdle()
            c.select(1)
            val retried = answer(0, finished = false, points = 10)
            api.testAnswer = retried.copy(test = retried.test.copy(status = "done"))
            c.check()
            advanceUntilIdle()
            c.next()
            advanceUntilIdle()
            assertNull(c.state.value.quiz)
            assertEquals(10, c.state.value.challengeResult)
        }

    @Test
    fun `a retried answer shows the answer the server stored`() =
        runTest {
            api.challenge = testDto(id = 30, kind = "challenge", answers = listOf(null))
            val c = loaded()
            c.startChallenge()
            advanceUntilIdle()
            c.select(0)
            val stored = answer(0, finished = false, points = 0)
            api.testAnswer = stored.copy(test = stored.test.copy(questions = testDto(answers = listOf(2)).questions))
            c.check()
            advanceUntilIdle()
            assertEquals(
                2,
                c.state.value.quiz!!
                    .selected,
            )
        }

    @Test
    fun `a challenge finished after the dialog was dismissed records its result`() =
        runTest {
            api.challenge = testDto(id = 30, kind = "challenge", answers = listOf(null))
            val c = loaded()
            c.startChallenge()
            advanceUntilIdle()
            c.select(1)
            api.testAnswer = answer(0, finished = true, points = 10)
            val gate = CompletableDeferred<Unit>()
            api.answerGate = gate
            c.check()
            advanceUntilIdle()
            c.dismissQuiz()
            gate.complete(Unit)
            advanceUntilIdle()
            assertNull(c.state.value.quiz)
            assertEquals(10, c.state.value.challengeResult)
        }

    @Test
    fun `a late answer does not touch a newer quiz`() =
        runTest {
            api.challenge = testDto(id = 40, kind = "warmup", answers = listOf(null, null, null))
            val c = loaded()
            c.startWarmUp()
            advanceUntilIdle()
            c.select(1)
            val gate = CompletableDeferred<Unit>()
            api.answerGate = gate
            c.check()
            advanceUntilIdle()
            c.dismissQuiz()
            api.challenge = testDto(id = 30, kind = "challenge", answers = listOf(null))
            c.startChallenge()
            advanceUntilIdle()
            gate.complete(Unit)
            advanceUntilIdle()
            val quiz = c.state.value.quiz!!
            assertEquals(30L, quiz.test.id)
            assertNull(quiz.feedback)
            assertNull(c.state.value.challengeResult)
        }
}
