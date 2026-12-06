package app.learnmate.ui.gradedtest

import app.learnmate.data.api.TestAnswerDto
import app.learnmate.data.api.TestDto
import app.learnmate.data.api.TestQuestionDto
import app.learnmate.data.api.TestSourceDto
import app.learnmate.session.gradedtest.TestUiState

private val options = listOf("Oxygen and sugar", "Carbon dioxide and water", "Sunlight and soil", "Water and oxygen")

private fun sampleTest(kind: String) =
    TestDto(
        id = 21,
        sessionId = 7,
        kind = kind,
        status = "in_progress",
        total = 5,
        currentIndex = 2,
        pointsSoFar = 40,
        questions =
            List(5) { TestQuestionDto(it, "What does a plant take in to make its food?", options) },
    )

fun testMainSample(kind: String = "daily") = TestUiState(loading = false, test = sampleTest(kind), index = 2, selected = 1)

val testFeedbackSample =
    run {
        val test = sampleTest("daily")
        TestUiState(
            loading = false,
            test = test,
            index = 2,
            selected = 0,
            feedback =
                TestAnswerDto(
                    correct = false,
                    correctIndex = 1,
                    explanation = "Plants take in carbon dioxide and water, then use sunlight to turn them into sugar.",
                    source = TestSourceDto("Science notes", "Plants", 33),
                    pointsSoFar = 40,
                    finished = false,
                    test = test,
                ),
        )
    }

val testLoadingSample = TestUiState()
val testFailedSample = TestUiState(loading = false, error = "Can't reach the server.")
