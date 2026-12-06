package app.learnmate.session.home

import app.learnmate.data.api.ApiError
import app.learnmate.data.api.TestAnswerDto
import app.learnmate.data.assess.AssessRepository
import app.learnmate.data.assess.ChallengeKind
import app.learnmate.data.plan.PlanRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Holds the S04 logic; the screen only draws [state] and forwards taps. */
class SessionHomeController(
    private val sessionId: Long,
    private val plans: PlanRepository,
    private val assess: AssessRepository,
    private val childName: suspend () -> String?,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(SessionHomeUiState())
    val state: StateFlow<SessionHomeUiState> = _state

    fun load() {
        scope.launch {
            try {
                val name = childName() ?: ""
                val plan = plans.plan(sessionId)
                val progress = plans.progress()
                _state.update { it.copy(childName = name, plan = plan, progress = progress, error = null) }
            } catch (e: ApiError) {
                _state.update { it.copy(error = e.message) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    fun startWarmUp() = open(ChallengeKind.WARMUP)

    fun startChallenge() {
        if (_state.value.challengeResult == null) open(ChallengeKind.CHALLENGE)
    }

    fun select(option: Int) {
        val quiz = _state.value.quiz ?: return
        if (quiz.feedback != null || quiz.busy) return
        _state.update { it.copy(quiz = quiz.copy(selected = option)) }
    }

    fun check() {
        val quiz = _state.value.quiz ?: return
        val selected = quiz.selected ?: return
        if (quiz.busy || quiz.feedback != null) return
        val question = quiz.test.questions.getOrNull(quiz.index) ?: return
        _state.update { it.copy(quiz = quiz.copy(busy = true)) }
        scope.launch {
            try {
                val feedback = assess.answer(quiz.test.id, question.position, selected)
                // A retry returns the answer the server stored, which may differ from the pick just made.
                val accepted =
                    feedback.test.questions
                        .firstOrNull { it.position == question.position }
                        ?.answerIndex ?: selected
                updateQuiz(quiz) { it.copy(selected = accepted, feedback = feedback) }
                // The server has awarded the points by now, whether or not the dialog is still open.
                if (feedback.isComplete()) {
                    if (quiz.kind == ChallengeKind.CHALLENGE) _state.update { it.copy(challengeResult = feedback.pointsSoFar) }
                    refresh()
                }
            } catch (e: ApiError) {
                _state.update { it.copy(error = e.message) }
            } finally {
                updateQuiz(quiz) { it.copy(busy = false) }
            }
        }
    }

    fun next() {
        val quiz = _state.value.quiz ?: return
        val feedback = quiz.feedback ?: return
        if (quiz.busy) return
        if (feedback.isComplete()) {
            finish(quiz.kind, feedback.pointsSoFar)
        } else {
            val index = (quiz.index + 1).coerceAtMost(feedback.test.questions.lastIndex)
            _state.update { it.copy(quiz = QuizState(quiz.kind, feedback.test, index)) }
        }
    }

    /** The server keeps the test; reopening resumes at its current question. */
    fun dismissQuiz() = _state.update { it.copy(quiz = null) }

    fun dismissError() = _state.update { it.copy(error = null) }

    private fun open(kind: ChallengeKind) {
        if (_state.value.starting || _state.value.quiz != null) return
        _state.update { it.copy(starting = true) }
        scope.launch {
            try {
                val test = assess.challenge(sessionId, kind)
                if (test.status == "done") {
                    if (kind == ChallengeKind.CHALLENGE) _state.update { it.copy(challengeResult = test.pointsSoFar) } else refresh()
                } else {
                    val index = test.currentIndex.coerceIn(0, maxOf(0, test.questions.lastIndex))
                    _state.update { it.copy(quiz = QuizState(kind, test, index)) }
                }
            } catch (e: ApiError.Invalid) {
                if (kind == ChallengeKind.WARMUP) skipWarmUp(e) else _state.update { it.copy(error = e.message) }
            } catch (e: ApiError.Conflict) {
                if (kind == ChallengeKind.WARMUP) refresh() else _state.update { it.copy(error = e.message) }
            } catch (e: ApiError) {
                _state.update { it.copy(error = e.message) }
            } finally {
                _state.update { it.copy(starting = false) }
            }
        }
    }

    /** No material to ask about: skip the step so the student can still continue. */
    private suspend fun skipWarmUp(cause: ApiError) {
        try {
            val plan = plans.skip(sessionId, "warmup")
            _state.update { it.copy(plan = plan, error = cause.message) }
        } catch (e: ApiError) {
            _state.update { it.copy(error = e.message) }
        }
    }

    private fun finish(
        kind: ChallengeKind,
        points: Int,
    ) {
        _state.update { it.copy(quiz = null, challengeResult = if (kind == ChallengeKind.CHALLENGE) points else it.challengeResult) }
    }

    /** Reloads plan and progress: the server marks the warm-up done and awards points itself. */
    private suspend fun refresh() {
        try {
            val plan = plans.plan(sessionId)
            val progress = plans.progress()
            _state.update { it.copy(plan = plan, progress = progress) }
        } catch (e: ApiError) {
            _state.update { it.copy(error = e.message) }
        }
    }

    /** Applies [change] only if the open quiz is still the one that sent the request. */
    private fun updateQuiz(
        sent: QuizState,
        change: (QuizState) -> QuizState,
    ) = _state.update { s ->
        val open = s.quiz
        if (open != null && open.test.id == sent.test.id && open.index == sent.index) s.copy(quiz = change(open)) else s
    }
}

/** A retried answer on a finished test comes back with `finished = false` but a done test. */
fun TestAnswerDto.isComplete(): Boolean = finished || test.status == "done"
