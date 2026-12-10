package app.learnmate.ui.result

import app.learnmate.data.api.TestDto
import app.learnmate.data.api.TestQuestionDto
import app.learnmate.data.api.TestResultDto
import app.learnmate.data.api.TestSourceDto
import app.learnmate.data.api.progressDto
import app.learnmate.session.result.TestResultUiState

private val options = listOf("Oxygen and sugar", "Carbon dioxide and water", "Sunlight and soil", "Water and oxygen")

/** A graded daily test, 5 questions; [wrongCount] of them answered wrong (option 0, the right one is 1). */
fun doneTest(
    wrongCount: Int = 1,
    delivery: String? = "sent",
    kind: String = "daily",
): TestDto {
    val right = 5 - wrongCount
    return TestDto(
        id = 21,
        sessionId = 7,
        kind = kind,
        status = "done",
        total = 5,
        currentIndex = 5,
        pointsSoFar = right * 20,
        questions =
            List(5) {
                TestQuestionDto(
                    position = it,
                    prompt = "What does a plant take in to make its food?",
                    options = options,
                    answerIndex = if (it < wrongCount) 0 else 1,
                    correctIndex = 1,
                    explanation = "Because.",
                    source = TestSourceDto("Science notes", "Plants", 33),
                )
            },
        result = TestResultDto(right * 20, if (right == 5) "A" else "B", right, 5, right * 20, true, delivery),
    )
}

fun resultMainSample(
    delivery: String? = "sent",
    wrongCount: Int = 1,
    newBadge: String? = "streak_7",
) = TestResultUiState(
    test = doneTest(wrongCount, delivery),
    topic = "Photosynthesis",
    childName = "Omar",
    progress = progressDto().copy(streakDays = 7, level = progressDto().level.copy(number = 4)),
    newBadge = newBadge,
)
