package app.learnmate.session.result

import app.learnmate.data.api.ProgressDto
import app.learnmate.data.api.TestDto
import app.learnmate.data.api.TestQuestionDto
import app.learnmate.data.api.TestResultDto

data class TestResultUiState(
    val loading: Boolean = false,
    /** The graded test, status done. */
    val test: TestDto? = null,
    val topic: String? = null,
    val childName: String? = null,
    /** Null: the streak and level tiles are hidden. */
    val progress: ProgressDto? = null,
    /** Badge id. */
    val newBadge: String? = null,
    val bonus: TestDto? = null,
    val error: String? = null,
) {
    val result: TestResultDto? get() = test?.result
    val wrong: List<TestQuestionDto>
        get() = test?.questions.orEmpty().filter { it.answerIndex != null && it.answerIndex != it.correctIndex }
    val bonusDone: Boolean get() = bonus?.status == "done"
}
