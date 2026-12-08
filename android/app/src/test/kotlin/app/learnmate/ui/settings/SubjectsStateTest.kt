package app.learnmate.ui.settings

import app.learnmate.data.api.MaterialDto
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SubjectsStateTest {
    @Test
    fun `summary without material`() = assertEquals("No material yet", subjectSummary(0, null, null))

    @Test
    fun `summary with average`() = assertEquals("3 materials · average 82% B", subjectSummary(3, 82, "done"))

    @Test
    fun `summary singular with missed test`() = assertEquals("1 material · last test missed", subjectSummary(1, null, "missed"))

    @Test
    fun `summary with grades but no material`() = assertEquals("No material yet · average 78% C", subjectSummary(0, 78, null))

    @Test
    fun `summary of a plain subject is the count`() = assertEquals("2 materials", subjectSummary(2, null, "done"))

    @Test
    fun `newest first sorts by created at then id`() {
        fun m(
            id: Long,
            at: String,
        ) = MaterialDto(id = id, subjectId = 1, title = "t$id", kind = "upload", status = "ready", createdAt = at)
        val sorted = newestFirst(listOf(m(1, "2026-01-01T10:00:00Z"), m(3, "2026-01-02T10:00:00Z"), m(2, "2026-01-02T10:00:00Z")))
        assertEquals(listOf(3L, 2L, 1L), sorted.map { it.id })
    }

    @Test
    fun `valid name trims and limits`() {
        assertFalse(validName("  "))
        assertTrue(validName("Maths"))
        assertTrue(validName("a".repeat(100)))
        assertFalse(validName("a".repeat(101)))
    }

    @Test
    fun `dialog titles`() {
        assertEquals("Add a subject", SubjectDialog.Add().title())
        assertEquals("Rename subject", SubjectDialog.Rename(1, "x").title())
        assertEquals("Delete Science?", SubjectDialog.DeleteSubject(1, "Science").title())
        assertEquals("Delete this material?", SubjectDialog.DeleteMaterial(1, "x").title())
    }
}
