package app.learnmate.session.home

import app.learnmate.data.api.PlanDto
import app.learnmate.data.api.ProgressDto
import app.learnmate.data.api.TestAnswerDto
import app.learnmate.data.api.TestDto
import app.learnmate.data.assess.ChallengeKind

data class QuizState(
    val kind: ChallengeKind,
    val test: TestDto,
    /** Position into test.questions. */
    val index: Int,
    val selected: Int? = null,
    val feedback: TestAnswerDto? = null,
    val busy: Boolean = false,
)

data class SessionHomeUiState(
    val loading: Boolean = true,
    val childName: String = "",
    val plan: PlanDto? = null,
    val progress: ProgressDto? = null,
    val quiz: QuizState? = null,
    /** Points from the short challenge once finished; null means not played. */
    val challengeResult: Int? = null,
    /** Creating a warm-up or challenge (an AI call): buttons are disabled. */
    val starting: Boolean = false,
    val error: String? = null,
)
