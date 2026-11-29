package app.learnmate.ui.home

import app.learnmate.data.api.ApiError
import app.learnmate.data.home.HomeRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val ALL_RESULTS_LIMIT = 50

/** Holds the S01 home logic; the screen only draws [state] and forwards taps. */
class ParentHomeController(
    private val home: HomeRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(ParentHomeUiState())
    val state: StateFlow<ParentHomeUiState> = _state.asStateFlow()

    fun load() {
        _state.update { it.copy(loading = true, loadFailed = false, allFailed = false) }
        scope.launch {
            try {
                val dto = home.home()
                _state.update { it.copy(home = dto, loading = false, allResults = null) }
            } catch (_: ApiError) {
                _state.update { it.copy(loading = false, loadFailed = true) }
            }
        }
    }

    fun showAll() {
        val s = _state.value
        if (s.home == null || s.allResults != null || s.allLoading) return
        _state.update { it.copy(allLoading = true, allFailed = false) }
        scope.launch {
            try {
                val rows = home.recentTests(ALL_RESULTS_LIMIT)
                _state.update { it.copy(allResults = rows, allLoading = false) }
            } catch (_: ApiError) {
                _state.update { it.copy(allLoading = false, allFailed = true) }
            }
        }
    }

    fun retry() {
        val s = _state.value
        if (s.allFailed && s.home != null && !s.loadFailed) showAll() else load()
    }
}
