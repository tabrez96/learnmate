package app.learnmate.ui.handover

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class HandOverStateTest {
    private val learn =
        HandOverUiState(
            childName = "Omar",
            subjectName = "Science",
            scopeLine = "Science notes, chapter 4: Photosynthesis",
            type = "learn",
            questionCount = 5,
        )

    @Test
    fun learnSummaryHasFourItems() {
        val items = learn.summary
        assertEquals(
            listOf(
                "Science",
                "Lesson, then a 5-question test",
                "If Omar leaves Learnmate or stops using it",
                "Answers come from the books",
            ),
            items.map { it.title },
        )
        assertEquals("Science notes, chapter 4: Photosynthesis", items[0].subtitle)
        assertEquals("The session always ends with a test. The grade goes to Telegram.", items[1].subtitle)
        assertEquals("Omar can choose to check a question outside the books; those answers are marked.", items[3].subtitle)
    }

    @Test
    fun testOnlySummaryDropsBooksItem() {
        val items = learn.copy(type = "test_only", questionCount = 10).summary
        assertEquals(3, items.size)
        assertEquals("Test only: 10 questions, no lesson", items[1].title)
    }

    @Test
    fun recapSummaryNamesRecapLesson() {
        assertEquals("Recap lesson, then a 5-question test", learn.copy(type = "recap").summary[1].title)
    }

    @Test
    fun missingChildNameFallsBack() {
        val items = learn.copy(childName = null).summary
        assertEquals("If your child leaves Learnmate or stops using it", items[2].title)
        assertEquals(true, items[3].subtitle.startsWith("Your child can"))
        assertEquals("your child", learn.copy(childName = " ").child)
    }

    @Test
    fun telegramLineNamesChild() {
        assertEquals("PIN sent to your Telegram too. Keep the screen away from Omar until you hand over.", learn.telegramLine())
    }

    @Test
    fun pinChipFormatsDayAndTime() {
        assertEquals("Session PIN · Monday 16 November, 18:35", pinChipText(ZonedDateTime.of(2026, 11, 16, 18, 35, 0, 0, ZoneOffset.UTC)))
    }
}
