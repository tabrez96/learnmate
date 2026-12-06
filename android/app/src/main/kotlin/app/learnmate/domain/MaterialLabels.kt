package app.learnmate.domain

import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.Locale

const val WORD_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
const val PHOTO_FIX = "This photo is too blurry to read. Retake it in good light with the whole page in view."

/** The server's message when a file had no readable text (`NO_TEXT_MESSAGE` in the ingest pipeline). */
private const val NO_TEXT_MESSAGE = "No text was found in this material."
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

/** "today", "yesterday", "9 days ago", "3 weeks ago", "2 months ago". */
fun lastStudied(
    at: Instant,
    now: ZonedDateTime,
): String {
    val days = ChronoUnit.DAYS.between(at.atZone(now.zone).toLocalDate(), now.toLocalDate())
    return when {
        days <= 0L -> "today"
        days == 1L -> "yesterday"
        days < 14L -> "$days days ago"
        days < 60L -> "${plural((days / 7).toInt(), "week")} ago"
        else -> "${plural((days / 30).toInt(), "month")} ago"
    }
}

/** "A"; "A and B"; "A, B and C". */
fun joinNames(names: List<String>): String =
    when (names.size) {
        0 -> ""
        1 -> names[0]
        else -> names.dropLast(1).joinToString(", ") + " and " + names.last()
    }

private fun plural(
    n: Int,
    word: String,
) = if (n == 1) "1 $word" else "$n ${word}s"

/** Server timestamps are naive UTC ISO strings; an explicit `Z` or offset is honoured. */
fun parseServerInstant(s: String): Instant =
    try {
        OffsetDateTime.parse(s).toInstant()
    } catch (_: DateTimeParseException) {
        LocalDateTime.parse(s).toInstant(ZoneOffset.UTC)
    }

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

/** "Reading... 2 of 4 pages"; just "Reading..." until the server knows the page count. */
fun uploadProgressText(
    pagesRead: Int,
    pagesTotal: Int?,
): String =
    if (pagesTotal != null && pagesTotal > 0) {
        "Reading... $pagesRead of $pagesTotal ${if (pagesTotal == 1) "page" else "pages"}"
    } else {
        "Reading..."
    }

fun uploadProgress(
    pagesRead: Int,
    pagesTotal: Int?,
): Float = if (pagesTotal == null || pagesTotal <= 0) 0f else (pagesRead.toFloat() / pagesTotal).coerceIn(0f, 1f)

/** Second line of a finished upload row: "Science notes photo". */
fun uploadMeta(
    subjectName: String,
    mime: String,
): String =
    when {
        mime.startsWith("image/") -> "$subjectName notes photo"
        mime == "application/pdf" -> "$subjectName PDF"
        mime == WORD_MIME -> "$subjectName Word document"
        else -> "$subjectName file"
    }

/** The plain fix shown under a row that couldn't be read. */
fun couldntReadFix(
    mimes: List<String>,
    serverError: String?,
): String =
    when {
        mimes.all { it.startsWith("image/") } && (serverError.isNullOrBlank() || serverError == NO_TEXT_MESSAGE) -> PHOTO_FIX
        !serverError.isNullOrBlank() -> serverError
        else -> "Couldn't read this file. Save it again and upload it."
    }
