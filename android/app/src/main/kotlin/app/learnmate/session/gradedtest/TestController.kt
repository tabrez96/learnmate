package app.learnmate.session.gradedtest

import app.learnmate.data.api.ApiError
import app.learnmate.data.api.TestDto
import app.learnmate.data.assess.AssessRepository
import app.learnmate.data.assess.ChallengeKind
import app.learnmate.session.home.isComplete
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Holds the S06 logic; the screen only draws [state] and forwards taps. */
class TestController(
    private val sessionId: Long,
    /** testId from the cached session row; null before the test was created. */
    private val cachedTestId: Long?,
    private val assess: AssessRepository,
    private val scope: CoroutineScope,
    /** Set for the ungraded bonus: the server returns the same test on every call, so a done bonus finishes at once. */
    private val challenge: ChallengeKind? = null,
) {
    private val _state = MutableStateFlow(TestUiState())
    val state: StateFlow<TestUiState> = _state

    fun load() {
        _state.update { it.copy(loading = true, error = null) }
        scope.launch {
            try {
                // createTest is idempotent on the server, so it is always safe to fall back to it.
                show(
                    if (challenge != null) {
                        assess.challenge(sessionId, challenge)
                    } else {
                        cachedTestId?.let { fetchOrNull(it) } ?: assess.createTest(sessionId)
                    },
                )
            } catch (e: ApiError) {
                _state.update { it.copy(error = e.message) }
            } finally {
                _state.update { it.copy(loading = false) }
            }
        }
    }

    fun select(option: Int) {
        val s = _state.value
        if (s.feedback != null || s.busy || s.test == null) return
        _state.update { it.copy(selected = option) }
    }

    fun check() {
        val sent = _state.value
        val test = sent.test ?: return
        val selected = sent.selected ?: return
        if (sent.busy || sent.feedback != null) return
        val question = sent.question ?: return
        _state.update { it.copy(busy = true, error = null) }
        scope.launch {
            try {
                val feedback = assess.answer(test.id, question.position, selected)
                // A retry returns the answer the server stored, which may differ from the pick just made.
                val accepted =
                    feedback.test.questions
                        .firstOrNull { it.position == question.position }
                        ?.answerIndex ?: selected
                updateIfSame(sent) { it.copy(selected = accepted, feedback = feedback) }
            } catch (e: ApiError.Conflict) {
                // Stale question, e.g. another device answered: show the message and take the server's position.
                _state.update { it.copy(error = e.message) }
                resync(test.id)
            } catch (e: ApiError) {
                _state.update { it.copy(error = e.message) }
            } finally {
                updateIfSame(sent) { it.copy(busy = false) }
            }
        }
    }

    fun next() {
        val s = _state.value
        val feedback = s.feedback ?: return
        if (s.busy) return
        // The server's index counts: another device may have answered further ahead.
        if (feedback.isComplete() || feedback.test.status != "in_progress" || feedback.test.currentIndex >= feedback.test.total) {
            _state.update { it.copy(finished = true) }
        } else {
            val index = feedback.test.currentIndex.coerceIn(0, feedback.test.questions.lastIndex)
            _state.update { it.copy(test = feedback.test, index = index, selected = null, feedback = null) }
        }
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    private suspend fun fetchOrNull(id: Long): TestDto? =
        try {
            assess.test(id)
        } catch (e: ApiError.NotFound) {
            null
        }

    private suspend fun resync(testId: Long) {
        try {
            show(assess.test(testId))
        } catch (e: ApiError) {
            _state.update { it.copy(error = e.message) }
        }
    }

    /** The server's `current_index` is authoritative, never the cached one. */
    private fun show(test: TestDto) {
        // Any status but in_progress (done, missed) is terminal: nothing left to answer.
        if (test.status != "in_progress" || test.currentIndex >= test.total) {
            _state.update { it.copy(test = test, finished = true) }
        } else {
            val index = test.currentIndex.coerceIn(0, maxOf(0, test.questions.lastIndex))
            _state.update { it.copy(test = test, index = index, selected = null, feedback = null, busy = false) }
        }
    }

    /** Applies [change] only if the screen still shows the question that sent the request. */
    private fun updateIfSame(
        sent: TestUiState,
        change: (TestUiState) -> TestUiState,
    ) = _state.update { s ->
        if (s.test?.id == sent.test?.id && s.index == sent.index) change(s) else s
    }
}
