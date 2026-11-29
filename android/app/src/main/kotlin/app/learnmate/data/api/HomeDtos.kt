package app.learnmate.data.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class HomeDto(
    @SerialName("child_name") val childName: String,
    val grade: Int,
    val level: LevelDto,
    @SerialName("streak_days") val streakDays: Int,
    val points: Int,
    @SerialName("sessions_this_week") val sessionsThisWeek: Int,
    @SerialName("days_this_week") val daysThisWeek: Int,
    @SerialName("average_grade") val averageGrade: AverageGradeDto? = null,
    val today: TodayDto,
    @SerialName("recent_tests") val recentTests: List<TestRowDto>,
    @SerialName("next_exam") val nextExam: NextExamDto? = null,
    @SerialName("telegram_handle") val telegramHandle: String? = null,
)

@Serializable
data class AverageGradeDto(
    @SerialName("score_pct") val scorePct: Int,
    val band: String,
)

@Serializable
data class TodayDto(
    val status: String,
    @SerialName("score_pct") val scorePct: Int? = null,
    val band: String? = null,
    val missed: Boolean = false,
)

@Serializable
data class TestRowDto(
    val id: Long,
    val type: String,
    val topic: String? = null,
    @SerialName("finished_at") val finishedAt: String? = null,
    val status: String,
    @SerialName("score_pct") val scorePct: Int? = null,
    val band: String? = null,
)

@Serializable
data class NextExamDto(
    @SerialName("subject_name") val subjectName: String,
    val date: String,
)
