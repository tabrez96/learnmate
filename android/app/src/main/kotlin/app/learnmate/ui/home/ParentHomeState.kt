package app.learnmate.ui.home

import app.learnmate.data.api.AverageGradeDto
import app.learnmate.data.api.HomeDto
import app.learnmate.data.api.LevelDto
import app.learnmate.data.api.TestRowDto
import app.learnmate.data.api.TodayDto
import app.learnmate.data.home.grade
import app.learnmate.domain.Grade
import app.learnmate.domain.GradeBand
import app.learnmate.ui.components.ChipTone
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.Locale

const val TODAY_BODY =
    "Pick a subject, then add today's notes or a Classroom link, or choose material you added before. " +
        "Nothing new? Recap a chapter or set a test."
const val RESULTS_ERROR = "Couldn't load results. Check the connection and try again."
const val NO_TESTS = "No tests yet. Grades appear here after the first test."
const val EXAM_NOTE = "Surprise tests can appear this week."

data class ParentHomeUiState(
    val loading: Boolean = true,
    val home: HomeDto? = null,
    val loadFailed: Boolean = false,
    // null = showing the 5 recent rows
    val allResults: List<TestRowDto>? = null,
    val allLoading: Boolean = false,
    val allFailed: Boolean = false,
) {
    val rows: List<TestRowDto> get() = allResults ?: home?.recentTests.orEmpty()
    val resultsFailed: Boolean get() = loadFailed || allFailed
    val showSkeleton: Boolean get() = loading && home == null
    val canShowAll: Boolean get() = home != null && allResults == null && !resultsFailed
}

enum class TodayStatus { None, Done }

fun todayStatus(t: TodayDto) = if (t.status == "done") TodayStatus.Done else TodayStatus.None

fun greeting(name: String?) = if (name == null) "Hi!" else "Hi! Here's $name's week"

fun levelLine(
    grade: Int,
    level: LevelDto,
) = "Grade $grade · Level ${level.number}, ${level.title}"

fun streakValue(days: Int) = if (days == 1) "1 day" else "$days days"

fun sessionsValue(
    done: Int,
    days: Int,
) = "$done of $days"

fun averageValue(avg: AverageGradeDto?) = (avg?.grade as? Grade.Scored)?.label ?: "–"

fun todayChip(t: TodayDto): Pair<String, ChipTone> =
    when (todayStatus(t)) {
        TodayStatus.None -> "No session yet" to ChipTone.Warn
        TodayStatus.Done ->
            when (val g = t.grade) {
                is Grade.Scored -> "Done, ${g.label}" to ChipTone.Ok
                Grade.Missed -> "Done, test missed" to ChipTone.Missed
                null -> "Done" to ChipTone.Ok
            }
    }

fun startLabel(t: TodayDto) = if (todayStatus(t) == TodayStatus.Done) "Start another session" else "Start today's session"

fun todayQuestion(name: String?) = "What is ${name ?: "your child"} studying today?"

fun gradeChip(g: Grade?): Pair<String, ChipTone>? =
    when (g) {
        null -> null
        Grade.Missed -> Grade.Missed.LABEL to ChipTone.Missed
        is Grade.Scored ->
            g.label to
                when (g.band) {
                    GradeBand.A, GradeBand.B -> ChipTone.Ok
                    GradeBand.C -> ChipTone.Blue
                    GradeBand.D, GradeBand.E -> ChipTone.Warn
                    GradeBand.F -> ChipTone.Bad
                }
    }

fun testTitle(row: TestRowDto): String {
    val kind =
        when (row.type) {
            "daily" -> "Daily test"
            "weekly" -> "Weekly test"
            "challenge" -> "Challenge"
            else -> "Test"
        }
    return if (row.topic.isNullOrBlank()) kind else "$kind · ${row.topic}"
}

private val Weekday = DateTimeFormatter.ofPattern("EEEE, HH:mm", Locale.ENGLISH)
private val DayMonth = DateTimeFormatter.ofPattern("d MMMM, HH:mm", Locale.ENGLISH)
private val Clock = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
private val ExamDay = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)

/** The server sends naive UTC ISO timestamps; shown in [now]'s zone. Blank when missing or unreadable. */
fun testTime(
    finishedAt: String?,
    now: ZonedDateTime,
): String {
    if (finishedAt == null) return ""
    val local =
        try {
            LocalDateTime.parse(finishedAt.removeSuffix("Z")).atZone(ZoneOffset.UTC).withZoneSameInstant(now.zone)
        } catch (_: DateTimeParseException) {
            return ""
        }
    return when (ChronoUnit.DAYS.between(local.toLocalDate(), now.toLocalDate())) {
        0L -> "Today, ${Clock.format(local)}"
        1L -> "Yesterday, ${Clock.format(local)}"
        in 2L..6L -> Weekday.format(local)
        else -> DayMonth.format(local)
    }
}

fun examDate(date: String): String =
    try {
        ExamDay.format(LocalDate.parse(date))
    } catch (_: DateTimeParseException) {
        date
    }

fun telegramText(handle: String?) =
    if (handle.isNullOrBlank()) {
        "Telegram isn't connected. Connect it in Settings."
    } else {
        "Grades and alerts go to Telegram: @${handle.removePrefix("@")}"
    }
