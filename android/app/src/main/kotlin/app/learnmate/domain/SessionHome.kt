package app.learnmate.domain

import app.learnmate.data.api.LevelDto
import app.learnmate.data.api.PlanDto
import app.learnmate.data.api.PlanStepDto
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

const val MISSED_TEST_NOTE = "The daily test isn't finished; it will be recorded as missed."

enum class PrimaryAction { WarmUp, Lesson, Test }

fun primaryAction(plan: PlanDto): PrimaryAction? =
    when (plan.currentStep) {
        "warmup" -> PrimaryAction.WarmUp
        "lesson" -> PrimaryAction.Lesson
        "test" -> PrimaryAction.Test
        else -> null
    }

fun primaryLabel(plan: PlanDto): String? =
    when (primaryAction(plan)) {
        PrimaryAction.WarmUp -> "Start the warm-up"
        PrimaryAction.Lesson -> if (plan.steps.any { it.kind == "recap" }) "Continue the recap" else "Continue the lesson"
        PrimaryAction.Test -> if (plan.testKind == "surprise") "Start the surprise test" else "Start the test"
        null -> null
    }

fun stepTitle(step: PlanStepDto): String =
    when (step.kind) {
        "warmup" -> "Warm-up challenge"
        "lesson" -> "Lesson with your mentor"
        "recap" -> step.topic?.let { "Recap: $it" } ?: "Recap"
        "daily" -> "Daily test"
        "weekly" -> "Weekly test"
        "surprise" -> "Surprise test"
        else -> "Test"
    }

fun stepSubtitle(
    step: PlanStepDto,
    chapterCount: Int,
): String {
    val n = step.questionCount ?: 0
    return when (step.kind) {
        "warmup" -> "$n quick questions to get going"
        "lesson" -> step.topic ?: "Today's material"
        "recap" -> "A quick look back with your mentor"
        "daily" -> "$n questions, always the last step"
        "weekly" -> "$n questions"
        "surprise" -> "$n questions · double points"
        else ->
            when (chapterCount) {
                0 -> "$n questions"
                1 -> "$n questions from 1 chapter"
                else -> "$n questions from $chapterCount chapters"
            }
    }
}

fun stepState(
    step: PlanStepDto,
    currentKey: String?,
): StepState =
    when {
        step.status == "done" || step.status == "skipped" -> StepState.Done
        step.key == currentKey -> StepState.Current
        else -> StepState.Upcoming
    }

fun heroTitle(
    childName: String,
    plan: PlanDto,
): String {
    val hi = if (childName.isBlank()) "Hi!" else "Hi $childName!"
    return if (plan.testKind == "test_only") "$hi Test time today" else "$hi Ready to learn?"
}

fun heroLine(plan: PlanDto): String {
    val topic = plan.topic
    val subject = plan.subject
    return when {
        plan.testKind == "test_only" -> "${topic ?: "Today's chapters"}. No lesson, just show what you know."
        topic == null -> "Today: your chosen material."
        subject == null -> "Today: $topic."
        else -> "Today: $topic, from your $subject notes."
    }
}

fun levelLine(level: LevelDto): String = "Level ${level.number} · ${level.title}"

fun nextLevelLine(level: LevelDto): String = "${level.toNext} points to ${level.nextTitle}"

fun levelFraction(
    points: Int,
    level: LevelDto,
): Float =
    if (level.nextAt <= level.floor) {
        1f
    } else {
        ((points - level.floor).toFloat() / (level.nextAt - level.floor)).coerceIn(0f, 1f)
    }

fun surpriseBanner(
    subject: String?,
    examDate: LocalDate,
    today: LocalDate,
    questions: Int,
): String {
    val days = ChronoUnit.DAYS.between(today, examDate)
    val weekday = examDate.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    val whenText =
        when (days) {
            1L -> "tomorrow"
            7L -> "next $weekday"
            else -> "on $weekday"
        }
    return "Your ${subject ?: "next"} exam is $whenText. Today's test is $questions exam questions, worth double points."
}

fun testMissed(plan: PlanDto): Boolean = plan.steps.firstOrNull { it.key == "test" }?.status != "done"

fun pointsChip(step: PlanStepDto): String? = if (step.status == "done" && step.points > 0) "+${step.points}" else null
