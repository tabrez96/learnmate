package app.learnmate.ui.material

import app.learnmate.data.api.LastResultDto
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TodaysMaterialStateTest {
    private val maths = mathsState(S02Mode.TestOnly)

    @Test
    fun `test groups only ready material with chapters`() {
        val extra = mathsMaterials()[0]
        val materials =
            mathsMaterials() +
                extra.copy(id = 23, status = "reading") +
                extra.copy(id = 24, status = "failed") +
                extra.copy(id = 25, chapters = emptyList())
        val groups = maths.copy(materials = materials).testGroups
        assertEquals(listOf(21L, 22L), groups.map { it.first.id })
        assertEquals(listOf(201L, 202L), groups[0].second.map { it.id })
    }

    @Test
    fun `recap choices skip unstudied chapters and put the latest first`() {
        assertEquals(listOf(201L, 202L, 203L), maths.recapChoices.map { it.chapter.id })
    }

    @Test
    fun `recap suggestion is the lowest score`() {
        assertEquals(201L, maths.recapSuggestion?.chapter?.id)
    }

    @Test
    fun `recap suggestion tie goes to the older one`() {
        val tied =
            mathsMaterials().map { m ->
                m.copy(
                    chapters =
                        m.chapters.map { c ->
                            when (c.id) {
                                201L -> c.copy(lastResult = LastResultDto(70, "C", "2026-11-08T10:00:00"))
                                203L -> c.copy(lastResult = LastResultDto(70, "C", "2026-10-27T10:00:00"))
                                else -> c
                            }
                        },
                )
            }
        assertEquals(
            203L,
            maths
                .copy(materials = tied)
                .recapSuggestion
                ?.chapter
                ?.id,
        )
    }

    @Test
    fun `no suggestion without studied chapters`() {
        assertEquals(null, maths.copy(materials = emptyList()).recapSuggestion)
        assertTrue(maths.copy(materials = emptyList()).nothingToTest)
        assertFalse(maths.nothingToTest)
    }

    @Test
    fun `can continue per mode`() {
        assertFalse(maths.canContinue)
        assertTrue(maths.copy(testChapterIds = setOf(202L)).canContinue)
        assertFalse(maths.copy(testChapterIds = setOf(999L)).canContinue)
        val recap = mathsState(S02Mode.Recap)
        assertFalse(recap.canContinue)
        assertTrue(recap.copy(recapChapterId = 203).canContinue)
        assertFalse(recap.copy(recapChapterId = 204).canContinue)
        assertFalse(maths.copy(testChapterIds = setOf(202L), continuing = true).canContinue)
    }

    @Test
    fun summaries() {
        assertEquals(
            "A 10-question Maths test on Fractions and Decimals. The grade goes to Telegram.",
            testOnlySummary(10, "Maths", listOf("Fractions", "Decimals")).text,
        )
        assertEquals(
            "A 5-question Maths test on A, B and C. The grade goes to Telegram.",
            testOnlySummary(5, "Maths", listOf("A", "B", "C")).text,
        )
        assertEquals("Pick at least one chapter for a 10-question Maths test.", testOnlySummary(10, "Maths", emptyList()).text)
        assertEquals("A short recap lesson on Fractions, then a 5-question test.", recapSummary("Fractions").text)
        assertEquals("Pick a chapter to recap.", recapSummary(null).text)
    }

    @Test
    fun headers() {
        assertEquals("Which chapters should Omar be tested on?", headerFor(S02Mode.TestOnly, "Omar").first)
        assertEquals("Which chapters should be tested?", headerFor(S02Mode.TestOnly, null).first)
        assertEquals("Recap an earlier chapter", headerFor(S02Mode.Recap, "Omar").first)
        assertEquals("No new material today. Omar revises a chapter and finishes with a test.", headerFor(S02Mode.Recap, "Omar").second)
        assertEquals("What should Omar learn today?", headerFor(S02Mode.Learn, "Omar").first)
    }
}
