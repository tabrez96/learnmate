package app.learnmate.session.result

import app.learnmate.data.api.ApiError
import app.learnmate.data.assess.AssessRepository
import app.learnmate.data.family.FamilyRepository
import app.learnmate.data.plan.PlanRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val UNDELIVERED = setOf("pending", "retrying")

/** Holds the S07 logic: loads the graded result and keeps checking the Telegram status until the grade is sent. */
class TestResultController(
    private val sessionId: Long,
    /** testId from the cached session row; null when the cache was lost. */
    private val testId: Long?,
    /** Progress badges when the test opened; null when unknown, which hides the badge card. */
    private val badgesBefore: List<String>?,
    private val bonusTestId: Long?,
    private val assess: AssessRepository,
    private val plans: PlanRepository,
    private val family: FamilyRepository,
    private val scope: CoroutineScope,
    private val pollMillis: Long = 5_000,
) {
    private val _state = MutableStateFlow(TestResultUiState())
    val state: StateFlow<TestResultUiState> = _state
    private var job: Job? = null

    fun load() {
        job?.cancel()
        _state.update { it.copy(loading = true, error = null) }
        job =
            scope.launch {
                val test =
                    try {
                        // createTest is idempotent on the server and returns the finished test.
                        testId?.let { assess.test(it) } ?: assess.createTest(sessionId)
                    } catch (e: ApiError) {
                        _state.update { it.copy(error = e.message, loading = false) }
                        return@launch
                    }
                // The score shows at once; the extras fill in as they arrive.
                _state.update { it.copy(loading = false, test = test) }
                optional { plans.plan(sessionId).topic }?.let { topic -> _state.update { it.copy(topic = topic) } }
                optional { family.get()?.childName }?.let { name -> _state.update { it.copy(childName = name) } }
                optional { plans.progress() }?.let { progress ->
                    _state.update {
                        it.copy(
                            progress = progress,
                            newBadge = badgesBefore?.let { before -> progress.badges.firstOrNull { b -> b !in before } },
                        )
                    }
                }
                bonusTestId?.let { id -> optional { assess.test(id) } }?.let { bonus -> _state.update { it.copy(bonus = bonus) } }
                poll(test.id)
            }
    }

    private suspend fun poll(id: Long) {
        while (_state.value.result?.gradeDelivery in UNDELIVERED) {
            delay(pollMillis)
            try {
                val fresh = assess.test(id)
                _state.update { it.copy(test = fresh) }
            } catch (e: ApiError) {
                // Keep the last known status and try again.
            }
        }
    }

    /** A missing extra leaves its field empty; the score and the review list still show. */
    private suspend fun <T> optional(block: suspend () -> T?): T? =
        try {
            block()
        } catch (e: ApiError) {
            null
        }
}
