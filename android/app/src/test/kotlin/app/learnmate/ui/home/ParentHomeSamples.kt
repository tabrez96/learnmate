package app.learnmate.ui.home

import app.learnmate.data.api.AverageGradeDto
import app.learnmate.data.api.HomeDto
import app.learnmate.data.api.LevelDto
import app.learnmate.data.api.NextExamDto
import app.learnmate.data.api.TestRowDto
import app.learnmate.data.api.TodayDto
import java.time.ZoneOffset
import java.time.ZonedDateTime

val NOW: ZonedDateTime = ZonedDateTime.of(2026, 11, 17, 20, 0, 0, 0, ZoneOffset.UTC)

fun sampleHome(today: TodayDto = TodayDto("none")) =
    HomeDto(
        "Omar",
        7,
        LevelDto(4, "Explorer", "Scholar", 600, 900, 160),
        6,
        740,
        4,
        5,
        AverageGradeDto(82, "B"),
        today,
        listOf(
            TestRowDto(1, "daily", "Fractions", "2026-11-15T18:40:00", "done", 90, "A"),
            TestRowDto(2, "weekly", "Science and Maths", "2026-11-14T11:15:00", "done", 78, "C"),
            TestRowDto(3, "daily", "Photosynthesis", "2026-11-13T18:30:00", "missed", null, null),
        ),
        NextExamDto("Science", "2026-11-23"),
        "omars_parent",
    )
