package app.learnmate.session.gradedtest

import app.learnmate.data.api.TestAnswerDto
import app.learnmate.data.api.TestDto
import app.learnmate.data.api.TestQuestionDto

data class TestUiState(
    val loading: Boolean = true,
    val test: TestDto? = null,
    /** Question on screen (0-based). */
    val index: Int = 0,
    val selected: Int? = null,
    val feedback: TestAnswerDto? = null,
    val busy: Boolean = false,
    val error: String? = null,
    /** The test is over; the route navigates to S07 once. */
    val finished: Boolean = false,
) {
    val question: TestQuestionDto? get() = test?.questions?.getOrNull(index)
    val pointsSoFar: Int get() = feedback?.pointsSoFar ?: test?.pointsSoFar ?: 0
}
