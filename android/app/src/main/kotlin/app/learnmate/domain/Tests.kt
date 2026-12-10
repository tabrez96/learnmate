package app.learnmate.domain

import app.learnmate.data.api.PlanDto
import app.learnmate.data.api.TestSourceDto

fun testKindChip(kind: String): String =
    when (kind) {
        "weekly" -> "Weekly test"
        "surprise" -> "Surprise test"
        "test_only" -> "Test only"
        "bonus" -> "Bonus challenge"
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

fun resultChip(
    kind: String,
    topic: String?,
): String = if (topic.isNullOrBlank()) testKindChip(kind) else "${testKindChip(kind)} · $topic"

fun scoreLabel(pct: Int): String = "$pct%"

fun bandLine(
    band: String,
    right: Int,
    total: Int,
): String = "$band · $right of $total right"

fun greeting(name: String?): String = if (name.isNullOrBlank()) "Great work!" else "Great work, $name!"

fun pointsTile(points: Int): String = "+$points"

fun levelTile(number: Int): String = "Lv $number"

fun rightAnswerLine(option: String): String = "Right answer: $option"

fun bonusLine(points: Int): String = "Bonus challenge done: +$points points."

const val TELEGRAM_SENT = "Grade sent to your parent's Telegram."
const val TELEGRAM_PENDING = "Sending the grade to your parent's Telegram…"
const val TELEGRAM_SAVED = "Grade saved."
const val TELEGRAM_RETRYING = " Telegram isn't reachable right now. Learnmate keeps trying and sends it as soon as it can."

private val BADGE_CARDS =
    mapOf(
        "first_session" to ("First session" to "Your first study session is done."),
        "sessions_10" to ("10 sessions" to "Ten sessions finished. Nice rhythm!"),
        "sessions_50" to ("50 sessions" to "Fifty sessions. Impressive!"),
        "streak_3" to ("3-day streak" to "3 days in a row. Keep it going!"),
        "streak_7" to ("7-day streak" to "7 days in a row. Keep it going!"),
        "streak_30" to ("30-day streak" to "30 days in a row. Amazing!"),
        "perfect_test" to ("Perfect test" to "Every answer right."),
        "level_5" to ("Scholar" to "You reached level 5."),
        "first_challenge" to ("First challenge" to "Your first challenge is done."),
        "challenges_10" to ("10 challenges" to "Ten challenges done."),
    )

/** Title and line for the new-badge card, keyed by the server's badge ids (plan/progress.py BADGES). */
fun badgeCard(id: String): Pair<String, String> = BADGE_CARDS[id]?.let { (name, line) -> "New badge: $name" to line } ?: ("New badge" to "")
