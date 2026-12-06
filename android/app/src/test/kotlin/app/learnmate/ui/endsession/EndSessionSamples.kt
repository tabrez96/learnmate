package app.learnmate.ui.endsession

import app.learnmate.domain.EndSummary
import app.learnmate.domain.Grade
import app.learnmate.domain.GradeBand
import app.learnmate.domain.PinPadState
import app.learnmate.domain.TimelineEntry
import app.learnmate.session.end.EndMode
import app.learnmate.session.end.EndSessionUiState
import java.time.Instant

val sampleNow: Instant = Instant.parse("2026-01-01T19:12:00Z")

private val base = EndSessionUiState(childName = "Omar")

val mainSample = base.copy(pad = PinPadState(digits = "48"))

val wrongPinSample = base.copy(pad = PinPadState().wrong(sampleNow).wrong(sampleNow).wrong(sampleNow))

val lockedSample = base.copy(pad = (1..5).fold(PinPadState()) { pad, _ -> pad.wrong(sampleNow) }.copy(showWrong = false))

val pinSentSample = base.copy(pad = PinPadState(digits = "48"), pinSent = true)

val missedNoteSample = base.copy(testMissed = true, pad = PinPadState(digits = "48"))

// Fake value; the field shows it masked.
private const val SAMPLE_FALLBACK = "correct horse"

val fallbackSample = base.copy(mode = EndMode.Fallback, password = SAMPLE_FALLBACK, pad = PinPadState(fallbackAvailable = true))

val fallbackWrongSample = fallbackSample.copy(fallbackTriesLeft = 2)

private val timeline =
    listOf(
        TimelineEntry("18:36", "Session started"),
        TimelineEntry("18:51", "Left Learnmate"),
        TimelineEntry("19:08", "Back in Learnmate"),
        TimelineEntry("19:12", "Session ended"),
    )

private val summary =
    EndSummary(
        endedAt = sampleNow,
        studiedMin = 36,
        grade = Grade.Scored(80, GradeBand.B),
        points = 100,
        leftCount = 1,
        lockMinutes = emptyList(),
        forceEnded = false,
        timeline = timeline,
        synced = true,
    )

val endedSample = base.copy(mode = EndMode.Ended, summary = summary)

val endedWithLocksSample = endedSample.copy(summary = summary.copy(lockMinutes = listOf(2, 3)))

val endedOfflineSample =
    base.copy(
        mode = EndMode.Ended,
        summary =
            summary.copy(
                grade = Grade.Missed,
                points = null,
                leftCount = null,
                forceEnded = true,
                synced = false,
                timeline = listOf(timeline.first(), timeline.last().copy(label = "Force-ended with the fallback password")),
            ),
    )
