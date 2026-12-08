package app.learnmate.ui.settings

import app.learnmate.data.api.examDto
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class ExamsStateTest {
    private val today = LocalDate.of(2026, 11, 10)

    @Test
    fun `title uses the name after the subject`() {
        assertEquals("Science exam", examTitle("Science", null))
        assertEquals("Science exam", examTitle("Science", "  "))
        assertEquals("Science half-yearly", examTitle("Science", "half-yearly"))
        assertEquals("Science half-yearly", examTitle("Science", "Science half-yearly"))
        assertEquals("science half-yearly", examTitle("Science", " science half-yearly "))
        assertEquals("science", examTitle("Science", "science"))
        assertEquals("Art Artificial intelligence", examTitle("Art", "Artificial intelligence"))
    }

    @Test
    fun `date line has the year only for another year`() {
        assertEquals("Monday 23 November", examDateLine(LocalDate.of(2026, 11, 23), today))
        assertEquals("Monday 4 January 2027", examDateLine(LocalDate.of(2027, 1, 4), today))
    }

    @Test
    fun `upcoming drops past, keeps today and sorts by date then id`() {
        val list =
            listOf(
                examDto(1, date = "2026-11-09"),
                examDto(4, date = "2026-12-01"),
                examDto(3, date = "2026-11-10"),
                examDto(2, date = "2026-12-01"),
            )
        assertEquals(listOf(3L, 2L, 4L), upcomingExams(list, today).map { it.id })
    }

    @Test
    fun `can save needs a subject, a date and a short name`() {
        val ok = ExamDialog.Edit(subjectId = 1, date = today)
        assertTrue(ok.canSave())
        assertFalse(ok.copy(subjectId = null).canSave())
        assertFalse(ok.copy(date = null).canSave())
        assertFalse(ok.copy(name = "x".repeat(61)).canSave())
        assertTrue(ok.copy(name = "x".repeat(60)).canSave())
    }

    @Test
    fun `dialog titles`() {
        val edit = ExamDialog.Edit(examId = 1)
        assertEquals("Add exam", ExamDialog.Edit().title())
        assertEquals("Edit exam", edit.title())
        assertEquals("Remove Science exam?", ExamDialog.ConfirmRemove(1, "Science exam", edit).title())
    }
}
