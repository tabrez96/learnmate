package app.learnmate.domain

import app.learnmate.data.api.PlanDto
import app.learnmate.data.api.TestSourceDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TestsTest {
    private fun plan(step: String?) = PlanDto(7, "daily", null, step, emptyList())

    @Test
    fun `chip names every test kind`() {
        assertEquals("Daily test", testKindChip("daily"))
        assertEquals("Weekly test", testKindChip("weekly"))
        assertEquals("Surprise test", testKindChip("surprise"))
        assertEquals("Test only", testKindChip("test_only"))
        assertEquals("Daily test", testKindChip("anything"))
    }

    @Test
    fun `question label and progress count the question on screen`() {
        assertEquals("Question 3 of 5", questionLabel(2, 5))
        assertEquals(0.6f, testProgress(2, 5), 0.0001f)
        assertEquals(0f, testProgress(0, 0), 0f)
        assertEquals("⭐ 40 points so far", pointsSoFarLabel(40))
    }

    @Test
    fun `headline is kind for wrong answers`() {
        assertEquals("Not quite, and that's okay.", feedbackHeadline(false, 0))
        assertEquals("Yes! +10", feedbackHeadline(true, 10))
        assertEquals("Yes!", feedbackHeadline(true, 0))
    }

    @Test
    fun `source line uses page, else chapter`() {
        assertEquals("From: Science notes, p.33", testSourceLine(TestSourceDto("Science notes", "Plants", 33)))
        assertEquals("From: Science notes, Plants", testSourceLine(TestSourceDto("Science notes", "Plants", null)))
        assertNull(testSourceLine(null))
    }

    @Test
    fun `resumes only a started test on the test step`() {
        assertTrue(resumesTest(21, plan("test")))
        assertFalse(resumesTest(null, plan("test")))
        assertFalse(resumesTest(21, plan("lesson")))
    }

    @Test
    fun `result copy`() {
        assertEquals("Bonus challenge", testKindChip("bonus"))
        assertEquals("Daily test · Photosynthesis", resultChip("daily", "Photosynthesis"))
        assertEquals("Daily test", resultChip("daily", " "))
        assertEquals("80%", scoreLabel(80))
        assertEquals("B · 4 of 5 right", bandLine("B", 4, 5))
        assertEquals("Great work, Omar!", greeting("Omar"))
        assertEquals("Great work!", greeting(null))
        assertEquals("+80", pointsTile(80))
        assertEquals("Lv 4", levelTile(4))
        assertEquals("Right answer: Water", rightAnswerLine("Water"))
        assertEquals("Bonus challenge done: +30 points.", bonusLine(30))
    }

    @Test
    fun `badge cards are keyed by the server's ids`() {
        assertEquals("New badge: 7-day streak" to "7 days in a row. Keep it going!", badgeCard("streak_7"))
        assertEquals("New badge: Scholar" to "You reached level 5.", badgeCard("level_5"))
        assertEquals("New badge" to "", badgeCard("mystery"))
    }
}
