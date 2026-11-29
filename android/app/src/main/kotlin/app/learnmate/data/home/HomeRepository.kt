package app.learnmate.data.home

import app.learnmate.data.api.AverageGradeDto
import app.learnmate.data.api.HomeDto
import app.learnmate.data.api.LearnmateApi
import app.learnmate.data.api.TestRowDto
import app.learnmate.data.api.TodayDto
import app.learnmate.data.api.apiCall
import app.learnmate.domain.Grade
import app.learnmate.domain.GradeBand
import app.learnmate.domain.gradeBand
import app.learnmate.domain.gradeOf

class HomeRepository(
    private val api: LearnmateApi,
) {
    /** Throws [app.learnmate.data.api.ApiError.NotFound] before first-run setup. */
    suspend fun home(): HomeDto = apiCall { api.home() }

    suspend fun recentTests(limit: Int = 50): List<TestRowDto> = apiCall { api.recentTests(limit) }
}

/** A missed test is never 0%; see [gradeOf]. */
val TestRowDto.grade: Grade? get() = gradeOf(scorePct, band, missed = status == "missed")

val TodayDto.grade: Grade? get() = gradeOf(scorePct, band, missed)

val AverageGradeDto.grade: Grade
    get() = Grade.Scored(scorePct, GradeBand.entries.firstOrNull { it.name == band } ?: gradeBand(scorePct))
