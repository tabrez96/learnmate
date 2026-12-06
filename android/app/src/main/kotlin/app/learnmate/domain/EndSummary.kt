package app.learnmate.domain

import app.learnmate.data.api.SummaryDto
import app.learnmate.data.db.CurrentSessionEntity
import app.learnmate.session.mentor.elapsedMinutes
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class TimelineEntry(
    /** HH:mm, local time. */
    val time: String,
    val label: String,
)

data class EndSummary(
    val endedAt: Instant,
    val studiedMin: Int,
    /** Null when there was no test in this session. */
    val grade: Grade?,
    /** Null when ended offline: not known until the server has the end. */
    val points: Int?,
    /** Null when ended offline. */
    val leftCount: Int?,
    val lockMinutes: List<Int>,
    val forceEnded: Boolean,
    val timeline: List<TimelineEntry>,
    /** False when ended offline: the server gets it later. */
    val synced: Boolean,
)

private val HourMinute = DateTimeFormatter.ofPattern("HH:mm")

private fun clock(
    at: Instant,
    zone: ZoneId,
): String = HourMinute.format(at.atZone(zone))

fun summaryFrom(
    dto: SummaryDto,
    endedAt: Instant,
    zone: ZoneId,
): EndSummary =
    EndSummary(
        endedAt = endedAt,
        studiedMin = dto.studiedMin,
        grade = gradeOf(dto.scorePct, dto.band, dto.missed),
        points = dto.points,
        leftCount = dto.leftCount,
        lockMinutes = dto.lockMinutes,
        forceEnded = dto.forceEnded,
        timeline = dto.timeline.map { TimelineEntry(clock(parseServerInstant(it.at), zone), timelineLabel(it.type, dto.forceEnded)) },
        synced = true,
    )

fun offlineSummary(
    session: CurrentSessionEntity,
    testMissed: Boolean,
    forceEnded: Boolean,
    endedAt: Instant,
    zone: ZoneId,
): EndSummary {
    val started = session.startedAt?.let { TimelineEntry(clock(parseServerInstant(it), zone), timelineLabel("started", false)) }
    return EndSummary(
        endedAt = endedAt,
        studiedMin = elapsedMinutes(session.startedAt, endedAt.toEpochMilli()),
        grade = if (testMissed) Grade.Missed else null,
        points = null,
        leftCount = null,
        lockMinutes = emptyList(),
        forceEnded = forceEnded,
        timeline = listOfNotNull(started, TimelineEntry(clock(endedAt, zone), timelineLabel("ended", forceEnded))),
        synced = false,
    )
}

fun timelineLabel(
    type: String,
    forceEnded: Boolean,
): String =
    when (type) {
        "started" -> "Session started"
        "left" -> "Left Learnmate"
        "back" -> "Back in Learnmate"
        "locked" -> "Locked for no activity"
        "unlocked" -> "Unlocked by a parent"
        "pin_locked" -> "PIN pad locked after wrong tries"
        "ended" -> if (forceEnded) "Force-ended with the fallback password" else "Session ended"
        else -> type.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

fun recapLine(
    childName: String,
    studiedMin: Int,
): String {
    val minutes = if (studiedMin == 1) "1 minute" else "$studiedMin minutes"
    return if (childName.isBlank()) "Studied for $minutes." else "$childName studied for $minutes."
}

fun leftTile(count: Int?): String =
    when (count) {
        null -> "—"
        0 -> "Not once"
        1 -> "1 time"
        else -> "$count times"
    }

fun pointsTile(points: Int?): String = if (points == null) "—" else "+$points"

fun endedChip(
    endedAt: Instant,
    zone: ZoneId,
): String = "Session ended at ${clock(endedAt, zone)}"

fun gradeTile(grade: Grade?): String =
    when (grade) {
        null -> "—"
        is Grade.Scored -> grade.label
        Grade.Missed -> Grade.Missed.LABEL
    }

/** The fifth tile of the ended card; null when the inactivity lock never ran. */
fun locksTile(lockMinutes: List<Int>): String? = if (lockMinutes.isEmpty()) null else "${lockMinutes.size} ×, ${lockMinutes.sum()} min"
