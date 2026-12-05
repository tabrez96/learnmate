package app.learnmate.ui.handover

import java.time.ZoneOffset
import java.time.ZonedDateTime

fun sampleHandOver() =
    HandOverUiState(
        loading = false,
        childName = "Omar",
        subjectName = "Science",
        scopeLine = "Science notes, chapter 4: Photosynthesis",
        questionCount = 5,
        pin = "4827",
        pinMadeAt = ZonedDateTime.of(2026, 11, 16, 18, 35, 0, 0, ZoneOffset.UTC),
        telegramConnected = true,
    )
