package app.learnmate.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime

class MaterialLabelsTest {
    private val now = ZonedDateTime.of(2026, 11, 17, 20, 0, 0, 0, ZoneOffset.UTC)
    private val word = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

    private fun at(daysAgo: Long) = now.minusDays(daysAgo).toInstant()

    @Test
    fun `badges follow the first file type`() {
        assertEquals("PDF", fileTypeBadge("upload", listOf("application/pdf")))
        assertEquals("IMG", fileTypeBadge("upload", listOf("image/jpeg", "image/png")))
        assertEquals("DOC", fileTypeBadge("upload", listOf(word)))
        assertEquals("CLS", fileTypeBadge("classroom", listOf("application/pdf")))
        assertEquals("FILE", fileTypeBadge("upload", listOf("text/plain")))
        assertEquals("FILE", fileTypeBadge("upload", emptyList()))
    }

    @Test
    fun `meta says today and yesterday`() {
        assertEquals("Added today · 6 pages", materialMeta("upload", listOf("application/pdf"), 6, at(0), now))
        assertEquals("Added yesterday · 1 page", materialMeta("upload", listOf("application/pdf"), 1, at(1), now))
    }

    @Test
    fun `meta names the weekday within a week and the date after`() {
        assertEquals("Added Saturday · 6 pages", materialMeta("upload", listOf("application/pdf"), 6, at(3), now))
        assertEquals("Added 7 Nov · 6 pages", materialMeta("upload", listOf("application/pdf"), 6, at(10), now))
    }

    @Test
    fun `meta counts photos for image files`() {
        val three = listOf("image/png", "image/png", "image/png")
        assertEquals("Added 28 Oct · 3 photos", materialMeta("upload", three, null, Instant.parse("2026-10-28T09:00:00Z"), now))
        assertEquals("Added today · 1 photo", materialMeta("upload", listOf("image/png"), null, at(0), now))
    }

    @Test
    fun `classroom says linked and has no count`() {
        assertEquals("Linked 2 Nov", materialMeta("classroom", emptyList(), 4, Instant.parse("2026-11-02T09:00:00Z"), now))
    }

    @Test
    fun `no page total leaves the count out`() {
        assertEquals("Added today", materialMeta("upload", listOf("application/pdf"), null, at(0), now))
    }

    @Test
    fun `the day is judged in the zone of now`() {
        val late = ZonedDateTime.of(2026, 11, 17, 1, 0, 0, 0, ZoneOffset.ofHours(5))
        // 2026-11-16 21:00 UTC is 02:00 on the 17th at +5.
        assertEquals("Added today", materialMeta("upload", emptyList(), null, Instant.parse("2026-11-16T21:00:00Z"), late))
    }

    @Test
    fun `server timestamps parse as UTC with or without Z`() {
        assertEquals(Instant.parse("2026-11-02T09:00:00Z"), parseServerInstant("2026-11-02T09:00:00"))
        assertEquals(Instant.parse("2026-11-02T09:00:00Z"), parseServerInstant("2026-11-02T09:00:00Z"))
    }

    @Test
    fun `subject icons map to emoji with a fallback`() {
        assertEquals("🔬", subjectEmoji("flask"))
        assertEquals("📘", subjectEmoji("book"))
    }

    @Test
    fun `upload progress text and fraction`() {
        assertEquals("Reading... 2 of 4 pages", uploadProgressText(2, 4))
        assertEquals("Reading... 0 of 1 page", uploadProgressText(0, 1))
        assertEquals("Reading...", uploadProgressText(0, null))
        assertEquals(0.5f, uploadProgress(2, 4))
        assertEquals(0f, uploadProgress(2, null))
        assertEquals(0f, uploadProgress(2, 0))
        assertEquals(1f, uploadProgress(5, 4))
    }

    @Test
    fun `finished upload meta names the kind of file`() {
        assertEquals("Science notes photo", uploadMeta("Science", "image/jpeg"))
        assertEquals("Science PDF", uploadMeta("Science", "application/pdf"))
        assertEquals("Science Word document", uploadMeta("Science", word))
        assertEquals("Science file", uploadMeta("Science", "text/plain"))
    }

    @Test
    fun `couldnt read fix is the photo text only for unreadable images`() {
        val noText = "No text was found in this material."
        assertEquals(PHOTO_FIX, couldntReadFix(listOf("image/jpeg"), null))
        assertEquals(PHOTO_FIX, couldntReadFix(listOf("image/jpeg"), noText))
        assertEquals("AI is down. Try later.", couldntReadFix(listOf("image/jpeg"), "AI is down. Try later."))
        assertEquals("Save it again and upload it.", couldntReadFix(listOf("application/pdf"), "Save it again and upload it."))
        assertEquals("Couldn't read this file. Save it again and upload it.", couldntReadFix(listOf("application/pdf"), null))
    }

    @Test
    fun `last studied ranges`() {
        assertEquals("today", lastStudied(at(0), now))
        assertEquals("yesterday", lastStudied(at(1), now))
        assertEquals("9 days ago", lastStudied(at(9), now))
        assertEquals("3 weeks ago", lastStudied(at(21), now))
        assertEquals("2 months ago", lastStudied(at(75), now))
    }

    @Test
    fun `join names forms`() {
        assertEquals("", joinNames(emptyList()))
        assertEquals("A", joinNames(listOf("A")))
        assertEquals("A and B", joinNames(listOf("A", "B")))
        assertEquals("A, B and C", joinNames(listOf("A", "B", "C")))
    }
}
