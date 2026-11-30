package app.learnmate.ui.material

import app.learnmate.data.api.ApiError
import app.learnmate.data.api.SessionRequestDto
import app.learnmate.data.family.FamilyRepository
import app.learnmate.data.materials.MaterialRepository
import app.learnmate.data.session.SessionRepository
import app.learnmate.data.subjects.SubjectRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val CHAPTERS_LIMIT = 2000
private const val DEFAULT_QUESTIONS = 10

/** Holds the S02 logic; the screen only draws [state] and forwards taps. */
class TodaysMaterialController(
    private val subjects: SubjectRepository,
    private val materials: MaterialRepository,
    private val sessions: SessionRepository,
    private val family: FamilyRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(TodaysMaterialUiState())
    val state: StateFlow<TodaysMaterialUiState> = _state.asStateFlow()

    fun load() {
        _state.update { it.copy(loading = true, loadFailed = false) }
        scope.launch {
            val childName =
                try {
                    family.get()?.childName
                } catch (_: ApiError) {
                    null
                }
            try {
                val list = subjects.list()
                val current = _state.value.selectedSubjectId
                val picked = current?.takeIf { id -> list.any { it.id == id } } ?: list.firstOrNull()?.id
                _state.update { it.copy(loading = false, childName = childName, subjects = list, selectedSubjectId = picked) }
                if (picked != null) loadMaterials(picked)
            } catch (_: ApiError) {
                _state.update { it.copy(loading = false, loadFailed = true, childName = childName) }
            }
        }
    }

    fun selectSubject(id: Long) {
        if (_state.value.selectedSubjectId == id) return
        _state.update {
            it.copy(
                selectedSubjectId = id,
                checkedMaterialIds = emptySet(),
                materials = emptyList(),
                materialsFailed = false,
                alert = null,
            )
        }
        loadMaterials(id)
    }

    private var materialsRequest = 0L

    private fun loadMaterials(id: Long) {
        _state.update { it.copy(materialsLoading = true, materialsFailed = false) }
        val request = ++materialsRequest
        scope.launch {
            try {
                val list = materials.list(id)
                _state.update {
                    if (request == materialsRequest && it.selectedSubjectId == id) {
                        it.copy(materials = list, materialsLoading = false)
                    } else {
                        it
                    }
                }
            } catch (_: ApiError) {
                _state.update {
                    if (request == materialsRequest && it.selectedSubjectId == id) {
                        it.copy(materialsFailed = true, materialsLoading = false)
                    } else {
                        it
                    }
                }
            }
        }
    }

    fun toggleMaterial(id: Long) {
        _state.update { s ->
            if (s.materials.none { it.id == id && it.status == "ready" }) {
                s
            } else {
                val checked = if (id in s.checkedMaterialIds) s.checkedMaterialIds - id else s.checkedMaterialIds + id
                s.copy(checkedMaterialIds = checked, alert = null)
            }
        }
    }

    /** Kept for the upload step; not sent anywhere yet. */
    fun setChapters(text: String) = _state.update { it.copy(chaptersText = text.take(CHAPTERS_LIMIT)) }

    private var addSubjectInteraction = 0L

    fun openAddSubject() {
        addSubjectInteraction++
        _state.update { it.copy(addSubjectOpen = true) }
    }

    fun dismissAddSubject() {
        addSubjectInteraction++
        _state.update { it.copy(addSubjectOpen = false, addSubjectName = "", addSubjectError = null) }
    }

    fun setAddSubjectName(name: String) = _state.update { it.copy(addSubjectName = name, addSubjectError = null) }

    fun saveSubject() {
        val name = _state.value.addSubjectName.trim()
        if (name.isEmpty()) {
            _state.update { it.copy(addSubjectError = "Enter a subject name") }
            return
        }
        _state.update { it.copy(addingSubject = true) }
        val interaction = addSubjectInteraction
        scope.launch {
            try {
                val created = subjects.create(name)
                // The dialog may have been dismissed or reopened while this ran; then leave it alone.
                val current = interaction == addSubjectInteraction
                _state.update {
                    if (current) {
                        it.copy(subjects = it.subjects + created, addSubjectOpen = false, addSubjectName = "", addSubjectError = null)
                    } else {
                        it.copy(subjects = it.subjects + created)
                    }
                }
                if (current) selectSubject(created.id)
            } catch (e: ApiError.Conflict) {
                if (interaction == addSubjectInteraction) _state.update { it.copy(addSubjectError = e.detail) }
            } catch (e: ApiError) {
                if (interaction == addSubjectInteraction) {
                    _state.update { it.copy(addSubjectError = e.message ?: "Couldn't add the subject. Try again.") }
                }
            } finally {
                _state.update { it.copy(addingSubject = false) }
            }
        }
    }

    fun continueSession(onDone: () -> Unit) {
        val s = _state.value
        val subjectId = s.selectedSubjectId
        if (subjectId == null || !s.canContinue) return
        _state.update { it.copy(continuing = true, alert = null) }
        scope.launch {
            try {
                // Leaving S02 must not drop a session the server already created (and its one-time PIN).
                withContext(NonCancellable) {
                    sessions.create(
                        SessionRequestDto(
                            subjectId = subjectId,
                            type = "learn",
                            materialIds = s.checkedReadyIds.sorted(),
                            chapterIds = emptyList(),
                            questionCount = DEFAULT_QUESTIONS,
                        ),
                    )
                }
                // The session is cached by now; if the screen is gone, don't navigate.
                ensureActive()
                _state.update { it.copy(continuing = false) }
                onDone()
            } catch (e: ApiError.BudgetReached) {
                _state.update { it.copy(continuing = false, alert = S02Alert.Budget(e.detail)) }
            } catch (e: ApiError) {
                _state.update {
                    it.copy(
                        continuing = false,
                        alert = S02Alert.Failed(e.message ?: "Couldn't start the session. Try again."),
                    )
                }
            }
        }
    }

    fun retry() {
        val s = _state.value
        val id = s.selectedSubjectId
        if (s.loadFailed) {
            load()
        } else if (s.materialsFailed && id != null) {
            loadMaterials(id)
        }
    }
}
