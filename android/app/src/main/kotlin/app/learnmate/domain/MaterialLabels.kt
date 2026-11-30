package app.learnmate.domain

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private const val WORD_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
private val Weekday = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
private val DayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

/** Badge in the row: "CLS" for Classroom, else from the first file's MIME type: PDF, IMG, DOC; "FILE" otherwise. */
fun fileTypeBadge(
    kind: String,
    fileTypes: List<String>,
): String {
    if (kind == "classroom") return "CLS"
    val mime = fileTypes.firstOrNull().orEmpty()
    return when {
        mime == "application/pdf" -> "PDF"
        mime.startsWith("image/") -> "IMG"
        mime == WORD_MIME -> "DOC"
        else -> "FILE"
    }
}

/** "Added Sunday · 6 pages", "Added 28 Oct · 3 photos", "Linked 2 Nov". */
fun materialMeta(
    kind: String,
    fileTypes: List<String>,
    pagesTotal: Int?,
    createdAt: Instant,
    now: ZonedDateTime,
): String {
    val classroom = kind == "classroom"
    val day = createdAt.atZone(now.zone)
    val whenText =
        when (ChronoUnit.DAYS.between(day.toLocalDate(), now.toLocalDate())) {
            0L -> "today"
            1L -> "yesterday"
            in 2L..6L -> Weekday.format(day)
            else -> DayMonth.format(day)
        }
    val count =
        when {
            classroom -> null
            fileTypes.isNotEmpty() && fileTypes.all { it.startsWith("image/") } -> plural(fileTypes.size, "photo")
            pagesTotal != null -> plural(pagesTotal, "page")
            else -> null
        }
    return listOfNotNull("${if (classroom) "Linked" else "Added"} $whenText", count).joinToString(" · ")
}

private fun plural(
    n: Int,
    word: String,
) = if (n == 1) "1 $word" else "$n ${word}s"

/** Server timestamps are naive UTC ISO strings. */
fun parseServerInstant(s: String): Instant = LocalDateTime.parse(s.removeSuffix("Z")).toInstant(ZoneOffset.UTC)

/** The server stores an icon name per subject; the tiles draw an emoji. */
fun subjectEmoji(icon: String): String =
    when (icon) {
        "calculator" -> "➗"
        "flask" -> "🔬"
        "atom" -> "⚛️"
        "leaf" -> "🌿"
        "landmark" -> "🏛️"
        "globe" -> "🌍"
        "book-open" -> "📖"
        "laptop" -> "💻"
        else -> "📘"
    }
