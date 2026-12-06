package app.learnmate.domain

import app.learnmate.data.api.SummaryDto
import app.learnmate.data.api.TimelineItemDto
import app.learnmate.data.db.CurrentSessionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class EndSummaryTest {
    private val endedAt = Instant.parse("2026-01-01T19:12:00Z")
    private val zone = ZoneOffset.UTC

    private val dto =
        SummaryDto(
            studiedMin = 36,
            scorePct = 80,
            band = "B",
            points = 100,
            leftCount = 1,
            lockMinutes = listOf(2, 3),
            timeline =
                listOf(
                    TimelineItemDto("started", "2026-01-01T18:36:00Z"),
                    TimelineItemDto("left", "2026-01-01T18:51:00"),
                    TimelineItemDto("pin_locked", "2026-01-01T20:30:00+01:30"),
                    TimelineItemDto("ended", "2026-01-01T19:12:00Z"),
                ),
        )

    private val session =
        CurrentSessionEntity(
            id = 7,
            subjectId = 3,
            type = "revision",
            questionCount = 3,
            state = "ended",
            pinHash = null,
            pinVersion = 1,
            startedAt = "2026-01-01T18:30:00",
            updatedAtMs = 0,
        )

    @Test
    fun `summaryFrom maps grade, points, left count and timeline labels`() {
        val s = summaryFrom(dto, endedAt, zone)
        assertEquals(Grade.Scored(80, GradeBand.B), s.grade)
        assertEquals(100, s.points)
        assertEquals(1, s.leftCount)
        assertEquals(36, s.studiedMin)
        assertTrue(s.synced)
        assertEquals(
            listOf("Session started", "Left Learnmate", "PIN pad locked after wrong tries", "Session ended"),
            s.timeline.map { it.label },
        )
        assertEquals(listOf("18:36", "18:51", "19:00", "19:12"), s.timeline.map { it.time })
        assertEquals("2 ×, 5 min", locksTile(s.lockMinutes))
        assertNull(locksTile(emptyList()))
    }

    @Test
    fun `summaryFrom labels the ended entry as force-ended when forceEnded`() {
        val s = summaryFrom(dto.copy(forceEnded = true), endedAt, zone)
        assertTrue(s.forceEnded)
        assertEquals("Force-ended with the fallback password", s.timeline.last().label)
        assertEquals("Unlocked by a parent", timelineLabel("unlocked", false))
        assertEquals("Some new event", timelineLabel("some_new_event", false))
    }

    @Test
    fun `summaryFrom reads a missed test`() {
        assertEquals(Grade.Missed, summaryFrom(dto.copy(missed = true), endedAt, zone).grade)
        assertNull(summaryFrom(dto.copy(scorePct = null, band = null), endedAt, zone).grade)
        assertEquals("—", gradeTile(null))
        assertEquals("Missed", gradeTile(Grade.Missed))
        assertEquals("80% B", gradeTile(Grade.Scored(80, GradeBand.B)))
    }

    @Test
    fun `offlineSummary computes minutes from startedAt and marks the test missed when testMissed`() {
        val s = offlineSummary(session, testMissed = true, forceEnded = false, endedAt = endedAt, zone = zone)
        assertEquals(42, s.studiedMin)
        assertEquals(Grade.Missed, s.grade)
        assertNull(offlineSummary(session, false, false, endedAt, zone).grade)
        assertEquals(listOf("18:30" to "Session started", "19:12" to "Session ended"), s.timeline.map { it.time to it.label })
        assertEquals(
            listOf("19:12" to "Session ended"),
            offlineSummary(session.copy(startedAt = null), false, false, endedAt, zone).timeline.map {
                it.time to
                    it.label
            },
        )
    }

    @Test
    fun `offlineSummary leaves points and left count unknown and is not synced`() {
        val s = offlineSummary(session, false, true, endedAt, zone)
        assertNull(s.points)
        assertNull(s.leftCount)
        assertFalse(s.synced)
        assertTrue(s.forceEnded)
        assertEquals("Force-ended with the fallback password", s.timeline.last().label)
    }

    @Test
    fun `leftTile and pointsTile render unknown as a dash and pluralise`() {
        assertEquals("—", leftTile(null))
        assertEquals("Not once", leftTile(0))
        assertEquals("1 time", leftTile(1))
        assertEquals("3 times", leftTile(3))
        assertEquals("—", pointsTile(null))
        assertEquals("+100", pointsTile(100))
        assertEquals("Session ended at 19:12", endedChip(endedAt, zone))
    }

    @Test
    fun `recapLine uses singular minute and handles a blank name`() {
        assertEquals("Omar studied for 36 minutes.", recapLine("Omar", 36))
        assertEquals("Omar studied for 1 minute.", recapLine("Omar", 1))
        assertEquals("Studied for 5 minutes.", recapLine(" ", 5))
    }
}
