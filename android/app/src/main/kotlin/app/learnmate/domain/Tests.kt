package app.learnmate.domain

import app.learnmate.data.api.PlanDto
import app.learnmate.data.api.TestSourceDto

fun testKindChip(kind: String): String =
    when (kind) {
        "weekly" -> "Weekly test"
        "surprise" -> "Surprise test"
        "test_only" -> "Test only"
        else -> "Daily test"
    }

fun questionLabel(
    index: Int,
    total: Int,
): String = "Question ${index + 1} of $total"

/** The bar counts the question on screen: question 3 of 5 is 60 %. */
fun testProgress(
    index: Int,
    total: Int,
): Float = if (total <= 0) 0f else ((index + 1).toFloat() / total).coerceIn(0f, 1f)

fun pointsSoFarLabel(points: Int): String = "⭐ $points points so far"

/** Never shames a wrong answer (ux.md, tone of voice). */
fun feedbackHeadline(
    correct: Boolean,
    gained: Int,
): String =
    when {
        !correct -> "Not quite, and that's okay."
        gained > 0 -> "Yes! +$gained"
        else -> "Yes!"
    }

fun testSourceLine(source: TestSourceDto?): String? =
    source?.let {
        "From: ${it.material}, ${if (it.page != null) "p.${it.page}" else it.chapter}"
    }

/** S04 forwards to S06 after a restart: a graded test was started and the plan still points at it. */
fun resumesTest(
    cachedTestId: Long?,
    plan: PlanDto,
): Boolean = cachedTestId != null && plan.currentStep == "test"
