package app.learnmate.ui.settings

import app.learnmate.data.api.ExamPatchDto
import app.learnmate.data.api.ExamRequestDto
import app.learnmate.data.api.FakeLearnmateApi
import app.learnmate.data.api.examDto
import app.learnmate.data.api.httpError
import app.learnmate.data.exams.ExamRepository
import app.learnmate.ui.firstrun.NETWORK_ERROR
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class ExamsControllerTest {
    private val api = FakeLearnmateApi()
    private val date = LocalDate.of(2026, 12, 1)

    private fun TestScope.loaded(): ExamsController {
        api.exams = listOf(examDto(5, name = "half-yearly"))
        val c = ExamsController(ExamRepository(api), backgroundScope)
        c.load()
        runCurrent()
        return c
    }

    private fun ExamsController.fillAdd(name: String = "") {
        openAdd()
        setSubject(3)
        setDate(date)
        setName(name)
    }

    @Test
    fun `load lists exams`() =
        runTest {
            val c = loaded()
            assertEquals(
                listOf(5L),
                c.state.value.exams
                    .map { it.id },
            )
            assertFalse(c.state.value.loading)
        }

    @Test
    fun `load failure sets loadFailed`() =
        runTest {
            api.failures["exams"] = IOException("down")
            val c = ExamsController(ExamRepository(api), backgroundScope)
            c.load()
            runCurrent()
            assertTrue(c.state.value.loadFailed)
            assertFalse(c.state.value.loading)
        }

    @Test
    fun `openAdd does nothing after a failed load`() =
        runTest {
            api.failures["exams"] = IOException("down")
            val c = ExamsController(ExamRepository(api), backgroundScope)
            c.load()
            runCurrent()
            c.openAdd()
            assertNull(c.state.value.dialog)
        }

    @Test
    fun `an older load finishing last does not replace the newest list`() =
        runTest {
            val first = kotlinx.coroutines.CompletableDeferred<Unit>()
            val second = kotlinx.coroutines.CompletableDeferred<Unit>()
            api.examsGates.addLast(first)
            api.examsGates.addLast(second)
            val c = ExamsController(ExamRepository(api), backgroundScope)
            api.exams = listOf(examDto(5))
            c.load()
            runCurrent()
            api.exams = listOf(examDto(5), examDto(6, date = "2026-12-01"))
            c.load()
            runCurrent()
            second.complete(Unit)
            runCurrent()
            assertFalse(c.state.value.loading)
            first.complete(Unit)
            runCurrent()
            assertEquals(
                listOf(5L, 6L),
                c.state.value.exams
                    .map { it.id },
            )
            assertFalse(c.state.value.loading)
        }

    @Test
    fun `an older load keeps loading true until the newest finishes`() =
        runTest {
            val first = kotlinx.coroutines.CompletableDeferred<Unit>()
            val second = kotlinx.coroutines.CompletableDeferred<Unit>()
            api.examsGates.addLast(first)
            api.examsGates.addLast(second)
            val c = ExamsController(ExamRepository(api), backgroundScope)
            c.load()
            runCurrent()
            c.load()
            runCurrent()
            first.complete(Unit)
            runCurrent()
            assertTrue(c.state.value.loading)
            second.complete(Unit)
            runCurrent()
            assertFalse(c.state.value.loading)
        }

    @Test
    fun `add sends a null name when blank, appends and closes`() =
        runTest {
            val c = loaded()
            api.exam = examDto(6, date = "2026-12-01")
            c.fillAdd("  ")
            c.submit()
            runCurrent()
            assertEquals(ExamRequestDto(3, "2026-12-01", null), api.bodies.last())
            assertEquals(
                listOf(5L, 6L),
                c.state.value.exams
                    .map { it.id },
            )
            assertNull(c.state.value.dialog)
            assertFalse(c.state.value.busy)
        }

    @Test
    fun `submit without a subject or a date does not call the API`() =
        runTest {
            val c = loaded()
            c.openAdd()
            c.setDate(date)
            c.submit()
            c.openAdd()
            c.setSubject(3)
            c.submit()
            runCurrent()
            assertFalse(api.calls.contains("createExam"))
        }

    @Test
    fun `edit patches and replaces the row, always sending the name`() =
        runTest {
            val c = loaded()
            c.openEdit(5)
            assertEquals("half-yearly", (c.state.value.dialog as ExamDialog.Edit).name)
            c.setName("")
            api.exam = examDto(5, date = "2026-12-01")
            c.submit()
            runCurrent()
            assertEquals(ExamPatchDto(3, "2026-12-01", ""), api.bodies.last())
            assertNull(
                c.state.value.exams
                    .single()
                    .name,
            )
            assertNull(c.state.value.dialog)
        }

    @Test
    fun `remove asks first and cancel goes back to the same edit dialog`() =
        runTest {
            val c = loaded()
            c.openEdit(5)
            val edit = c.state.value.dialog
            c.openRemove()
            val confirm = c.state.value.dialog as ExamDialog.ConfirmRemove
            assertEquals("Science half-yearly", confirm.title)
            assertFalse(api.calls.contains("deleteExam"))
            c.cancelRemove()
            assertEquals(edit, c.state.value.dialog)
        }

    @Test
    fun `confirming removes the exam`() =
        runTest {
            val c = loaded()
            c.openEdit(5)
            c.openRemove()
            c.submit()
            runCurrent()
            assertTrue(api.calls.contains("deleteExam"))
            assertTrue(
                c.state.value.exams
                    .isEmpty(),
            )
            assertNull(c.state.value.dialog)
        }

    @Test
    fun `remove of an exam already gone counts as removed`() =
        runTest {
            val c = loaded()
            api.failures["deleteExam"] = httpError(404, """{"detail":"Exam not found"}""")
            api.exams = emptyList()
            c.openEdit(5)
            c.openRemove()
            c.submit()
            runCurrent()
            assertTrue(
                c.state.value.exams
                    .isEmpty(),
            )
            assertNull(c.state.value.dialog)
        }

    @Test
    fun `conflict on add shows the detail and reloads`() =
        runTest {
            val c = loaded()
            api.failures["createExam"] = httpError(409, """{"detail":"This subject already has an exam on that date"}""")
            c.fillAdd()
            c.submit()
            runCurrent()
            assertEquals(
                "This subject already has an exam on that date",
                c.state.value.dialog
                    ?.error,
            )
            assertEquals(2, api.calls.count { it == "exams" })
            assertFalse(c.state.value.busy)
        }

    @Test
    fun `invalid shows the detail without reloading`() =
        runTest {
            val c = loaded()
            api.failures["createExam"] = httpError(422, """{"detail":"Exam date is in the past"}""")
            c.fillAdd()
            c.submit()
            runCurrent()
            assertEquals(
                "Exam date is in the past",
                c.state.value.dialog
                    ?.error,
            )
            assertEquals(1, api.calls.count { it == "exams" })
        }

    @Test
    fun `edit of a vanished exam shows the detail and reloads`() =
        runTest {
            val c = loaded()
            api.failures["patchExam"] = httpError(404, """{"detail":"Exam not found"}""")
            c.openEdit(5)
            c.submit()
            runCurrent()
            assertEquals(
                "Exam not found",
                c.state.value.dialog
                    ?.error,
            )
            assertEquals(2, api.calls.count { it == "exams" })
        }

    @Test
    fun `network error shows the network copy and stays on the confirm dialog`() =
        runTest {
            val c = loaded()
            api.failures["deleteExam"] = IOException("down")
            c.openEdit(5)
            c.openRemove()
            c.submit()
            runCurrent()
            val d = c.state.value.dialog as ExamDialog.ConfirmRemove
            assertEquals(NETWORK_ERROR, d.error)
        }

    @Test
    fun `input is ignored while busy`() =
        runTest {
            val c = loaded()
            c.fillAdd()
            c.submit()
            c.setSubject(9)
            c.setName("late")
            c.dismissDialog()
            val d = c.state.value.dialog as ExamDialog.Edit
            assertEquals(3L, d.subjectId)
            assertEquals("", d.name)
            runCurrent()
        }

    @Test
    fun `name is capped`() =
        runTest {
            val c = loaded()
            c.openAdd()
            c.setName("x".repeat(80))
            assertEquals(EXAM_NAME_MAX, (c.state.value.dialog as ExamDialog.Edit).name.length)
        }
}
