package app.learnmate.domain

import app.learnmate.data.api.LevelDto
import app.learnmate.data.api.PlanDto
import app.learnmate.data.api.PlanStepDto
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class SessionHomeTest {
    private fun step(
        key: String,
        kind: String = key,
        status: String = "pending",
        n: Int? = null,
        topic: String? = null,
        points: Int = 0,
    ) = PlanStepDto(key, kind, status, n, topic, points = points)

    private fun plan(
        current: String?,
        testKind: String = "daily",
        steps: List<PlanStepDto> = emptyList(),
        subject: String? = "Science",
        topic: String? = "Photosynthesis",
    ) = PlanDto(7, testKind, "2026-12-14", current, steps, subject, topic, 1)

    private val level = LevelDto(4, "Explorer", "Scholar", 600, 800, 60)

    @Test
    fun `primary label follows the current step`() {
        assertEquals("Start the warm-up", primaryLabel(plan("warmup")))
        assertEquals("Continue the lesson", primaryLabel(plan("lesson", steps = listOf(step("lesson")))))
        assertEquals("Continue the recap", primaryLabel(plan("lesson", steps = listOf(step("lesson", "recap")))))
        assertEquals("Start the test", primaryLabel(plan("test")))
        assertEquals("Start the surprise test", primaryLabel(plan("test", "surprise")))
        assertNull(primaryLabel(plan(null)))
        assertEquals(PrimaryAction.Test, primaryAction(plan("test")))
        assertNull(primaryAction(plan(null)))
    }

    @Test
    fun `step titles`() {
        assertEquals("Warm-up challenge", stepTitle(step("warmup")))
        assertEquals("Lesson with your mentor", stepTitle(step("lesson")))
        assertEquals("Recap: Fractions", stepTitle(step("lesson", "recap", topic = "Fractions")))
        assertEquals("Recap", stepTitle(step("lesson", "recap")))
        assertEquals("Daily test", stepTitle(step("test", "daily")))
        assertEquals("Weekly test", stepTitle(step("test", "weekly")))
        assertEquals("Surprise test", stepTitle(step("test", "surprise")))
        assertEquals("Test", stepTitle(step("test", "test_only")))
    }

    @Test
    fun `step subtitles`() {
        assertEquals("3 quick questions to get going", stepSubtitle(step("warmup", n = 3), 1))
        assertEquals("Photosynthesis", stepSubtitle(step("lesson", topic = "Photosynthesis"), 1))
        assertEquals("Today's material", stepSubtitle(step("lesson"), 1))
        assertEquals("A quick look back with your mentor", stepSubtitle(step("lesson", "recap"), 1))
        assertEquals("5 questions, always the last step", stepSubtitle(step("test", "daily", n = 5), 1))
        assertEquals("15 questions", stepSubtitle(step("test", "weekly", n = 15), 1))
        assertEquals("8 questions · double points", stepSubtitle(step("test", "surprise", n = 8), 1))
        assertEquals("10 questions", stepSubtitle(step("test", "test_only", n = 10), 0))
        assertEquals("10 questions from 1 chapter", stepSubtitle(step("test", "test_only", n = 10), 1))
        assertEquals("10 questions from 2 chapters", stepSubtitle(step("test", "test_only", n = 10), 2))
    }

    @Test
    fun `step states`() {
        assertEquals(StepState.Done, stepState(step("warmup", status = "done"), "lesson"))
        assertEquals(StepState.Done, stepState(step("warmup", status = "skipped"), "lesson"))
        assertEquals(StepState.Current, stepState(step("lesson"), "lesson"))
        assertEquals(StepState.Upcoming, stepState(step("test"), "lesson"))
    }

    @Test
    fun `hero copy`() {
        assertEquals("Hi Omar! Ready to learn?", heroTitle("Omar", plan("lesson")))
        assertEquals("Hi! Ready to learn?", heroTitle(" ", plan("lesson")))
        assertEquals("Hi Omar! Test time today", heroTitle("Omar", plan("test", "test_only")))
        assertEquals("Today: Photosynthesis, from your Science notes.", heroLine(plan("lesson")))
        assertEquals("Today: Photosynthesis.", heroLine(plan("lesson", subject = null)))
        assertEquals("Today: your chosen material.", heroLine(plan("lesson", topic = null)))
        assertEquals("Photosynthesis. No lesson, just show what you know.", heroLine(plan("test", "test_only")))
        assertEquals("Today's chapters. No lesson, just show what you know.", heroLine(plan("test", "test_only", topic = null)))
    }

    @Test
    fun `level lines and fraction`() {
        assertEquals("Level 4 · Explorer", levelLine(level))
        assertEquals("60 points to Scholar", nextLevelLine(level))
        assertEquals(0.7f, levelFraction(740, level), 0.001f)
        assertEquals(0f, levelFraction(500, level), 0f)
        assertEquals(1f, levelFraction(900, level), 0f)
        assertEquals(1f, levelFraction(2000, level.copy(floor = 1000, nextAt = 1000)), 0f)
    }

    @Test
    fun `surprise banner wording`() {
        val exam = LocalDate.of(2026, 12, 14) // a Monday
        assertTrue(surpriseBanner("Science", exam, exam.minusDays(1), 8).startsWith("Your Science exam is tomorrow."))
        assertTrue(surpriseBanner("Science", exam, exam.minusDays(3), 8).contains("is on Monday."))
        assertEquals(
            "Your next exam is next Monday. Today's test is 8 exam questions, worth double points.",
            surpriseBanner(null, exam, exam.minusDays(7), 8),
        )
    }

    @Test
    fun `missed test and points chip`() {
        assertTrue(testMissed(plan("test", steps = listOf(step("test")))))
        assertFalse(testMissed(plan(null, steps = listOf(step("test", status = "done")))))
        assertEquals("+10", pointsChip(step("warmup", status = "done", points = 10)))
        assertNull(pointsChip(step("warmup", status = "done")))
        assertNull(pointsChip(step("warmup", status = "skipped", points = 10)))
    }
}
