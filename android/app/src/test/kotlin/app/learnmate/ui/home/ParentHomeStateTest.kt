package app.learnmate.ui.home

import app.learnmate.data.api.AverageGradeDto
import app.learnmate.data.api.LevelDto
import app.learnmate.data.api.TestRowDto
import app.learnmate.data.api.TodayDto
import app.learnmate.domain.Grade
import app.learnmate.domain.GradeBand
import app.learnmate.ui.components.ChipTone
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ParentHomeStateTest {
    @Test
    fun greetingAndLevelLine() {
        assertEquals("Hi! Here's Omar's week", greeting("Omar"))
        assertEquals("Hi!", greeting(null))
        assertEquals("Grade 7 · Level 4, Explorer", levelLine(7, LevelDto(4, "Explorer", "Scholar", 600, 900, 160)))
    }

    @Test
    fun statValues() {
        assertEquals("1 day", streakValue(1))
        assertEquals("6 days", streakValue(6))
        assertEquals("0 days", streakValue(0))
        assertEquals("4 of 5", sessionsValue(4, 5))
        assertEquals("82% B", averageValue(AverageGradeDto(82, "B")))
        assertEquals("–", averageValue(null))
    }

    @Test
    fun todayChipForEachStatus() {
        assertEquals("No session yet" to ChipTone.Warn, todayChip(TodayDto("none")))
        assertEquals("Done, 80% B" to ChipTone.Ok, todayChip(TodayDto("done", 80, "B")))
        assertEquals("Done, test missed" to ChipTone.Missed, todayChip(TodayDto("done", missed = true)))
        assertEquals("Done" to ChipTone.Ok, todayChip(TodayDto("done")))
    }

    @Test
    fun startLabelFollowsStatus() {
        assertEquals("Start today's session", startLabel(TodayDto("none")))
        assertEquals("Start another session", startLabel(TodayDto("done")))
    }

    @Test
    fun gradeChipToneForEachBand() {
        val tones =
            mapOf(
                GradeBand.A to ChipTone.Ok,
                GradeBand.B to ChipTone.Ok,
                GradeBand.C to ChipTone.Blue,
                GradeBand.D to ChipTone.Warn,
                GradeBand.E to ChipTone.Warn,
                GradeBand.F to ChipTone.Bad,
            )
        tones.forEach { (band, tone) -> assertEquals(tone, gradeChip(Grade.Scored(70, band))!!.second) }
        assertEquals("90% A", gradeChip(Grade.Scored(90, GradeBand.A))!!.first)
        val missed = gradeChip(Grade.Missed)!!
        assertEquals("Missed", missed.first)
        assertEquals(ChipTone.Missed, missed.second)
        assertFalse(missed.first.contains("%"))
        assertNull(gradeChip(null))
    }

    @Test
    fun testTitleForTypes() {
        fun row(
            type: String,
            topic: String?,
        ) = TestRowDto(1, type, topic, null, "done")
        assertEquals("Daily test · Fractions", testTitle(row("daily", "Fractions")))
        assertEquals("Weekly test", testTitle(row("weekly", null)))
        assertEquals("Challenge", testTitle(row("challenge", " ")))
        assertEquals("Test · X", testTitle(row("other", "X")))
    }

    @Test
    fun testTimeRelativeToNow() {
        assertEquals("Today, 18:40", testTime("2026-11-17T18:40:00", NOW))
        assertEquals("Yesterday, 18:40", testTime("2026-11-16T18:40:00", NOW))
        assertEquals("Sunday, 18:40", testTime("2026-11-15T18:40:00", NOW))
        assertEquals("2 November, 09:00", testTime("2026-11-02T09:00:00", NOW))
        assertEquals("Today, 18:40", testTime("2026-11-17T18:40:00.123456", NOW))
        assertEquals("Today, 18:40", testTime("2026-11-17T18:40:00Z", NOW))
        assertEquals("", testTime(null, NOW))
        assertEquals("", testTime("garbage", NOW))
    }

    @Test
    fun testTimeUsesNowsZone() {
        // 01:00 on the 18th at +05:00, so 18:40 UTC on the 17th is 23:40 local: yesterday
        val plus5 = NOW.withZoneSameInstant(java.time.ZoneOffset.ofHours(5))
        assertEquals("Yesterday, 23:40", testTime("2026-11-17T18:40:00", plus5))
    }

    @Test
    fun examDateFormat() {
        assertEquals("Monday 23 November", examDate("2026-11-23"))
        assertEquals("soon", examDate("soon"))
    }

    @Test
    fun telegramTextHandles() {
        val expected = "Grades and alerts go to Telegram: @omars_parent"
        assertEquals(expected, telegramText("omars_parent"))
        assertEquals(expected, telegramText("@omars_parent"))
        assertEquals("Telegram isn't connected. Connect it in Settings.", telegramText(null))
        assertEquals("Telegram isn't connected. Connect it in Settings.", telegramText(" "))
    }

    @Test
    fun uiStateDerivedFlags() {
        val initial = ParentHomeUiState()
        assertTrue(initial.showSkeleton)
        assertTrue(initial.rows.isEmpty())
        assertFalse(initial.canShowAll)

        val loaded = ParentHomeUiState(loading = false, home = sampleHome())
        assertFalse(loaded.showSkeleton)
        assertEquals(3, loaded.rows.size)
        assertTrue(loaded.canShowAll)

        val all = loaded.copy(allResults = loaded.rows.take(2))
        assertEquals(2, all.rows.size)
        assertFalse(all.canShowAll)

        val failed = loaded.copy(allFailed = true)
        assertTrue(failed.resultsFailed)
        assertFalse(failed.canShowAll)
        assertTrue(ParentHomeUiState(loading = false, loadFailed = true).resultsFailed)
    }
}
