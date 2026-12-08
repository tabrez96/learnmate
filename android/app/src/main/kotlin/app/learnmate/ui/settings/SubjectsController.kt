package app.learnmate.ui.settings

import app.learnmate.data.api.ApiError
import app.learnmate.data.materials.MaterialRepository
import app.learnmate.data.subjects.SubjectRepository
import app.learnmate.ui.firstrun.NETWORK_ERROR
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Holds the S09 subjects logic; the section only draws [state] and forwards taps. */
class SubjectsController(
    private val subjects: SubjectRepository,
    private val materials: MaterialRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(SubjectsUiState())
    val state: StateFlow<SubjectsUiState> = _state.asStateFlow()

    private var materialsJob: Job? = null

    fun load() {
        _state.update { it.copy(loading = true, loadFailed = false) }
        scope.launch {
            try {
                val list = subjects.list()
                _state.update {
                    val gone = it.openId != null && list.none { s -> s.id == it.openId }
                    it.copy(
                        loading = false,
                        subjects = list,
                        openId = if (gone) null else it.openId,
                        materials = if (gone) emptyList() else it.materials,
                    )
                }
            } catch (_: ApiError) {
                _state.update { it.copy(loading = false, loadFailed = true) }
            }
        }
    }

    fun toggle(id: Long) {
        val s = _state.value
        if (s.busy) return
        if (s.openId == id) {
            materialsJob?.cancel()
            _state.update { it.copy(openId = null, materials = emptyList(), materialsLoading = false, materialsFailed = false) }
        } else {
            _state.update { it.copy(openId = id, materials = emptyList(), materialsLoading = true, materialsFailed = false) }
            loadMaterials(id)
        }
    }

    /** Reloads the list and opens [id] with fresh material, after the add-material dialog saved something. */
    fun showSubject(id: Long) {
        _state.update { it.copy(openId = id, materials = emptyList(), materialsLoading = true, materialsFailed = false) }
        load()
        loadMaterials(id)
    }

    fun retryMaterials() {
        val id = _state.value.openId ?: return
        _state.update { it.copy(materialsLoading = true, materialsFailed = false) }
        loadMaterials(id)
    }

    private fun loadMaterials(id: Long) {
        materialsJob?.cancel()
        materialsJob =
            scope.launch {
                try {
                    val list = materials.list(id)
                    _state.update {
                        if (it.openId == id) it.copy(materials = newestFirst(list), materialsLoading = false) else it
                    }
                } catch (_: ApiError) {
                    _state.update { if (it.openId == id) it.copy(materialsLoading = false, materialsFailed = true) else it }
                }
            }
    }

    fun openAdd() = _state.update { it.copy(dialog = SubjectDialog.Add()) }

    fun openRename(id: Long) {
        val s = _state.value.subjects.firstOrNull { it.id == id } ?: return
        _state.update { it.copy(dialog = SubjectDialog.Rename(id, s.name)) }
    }

    fun openDeleteSubject(id: Long) {
        val s = _state.value.subjects.firstOrNull { it.id == id } ?: return
        _state.update { it.copy(dialog = SubjectDialog.DeleteSubject(id, s.name)) }
    }

    fun openDeleteMaterial(id: Long) {
        val m = _state.value.materials.firstOrNull { it.id == id } ?: return
        _state.update { it.copy(dialog = SubjectDialog.DeleteMaterial(id, m.title)) }
    }

    fun setName(v: String) =
        _state.update {
            if (it.busy) {
                it
            } else {
                when (val d = it.dialog) {
                    is SubjectDialog.Add -> it.copy(dialog = d.copy(name = v, error = null))
                    is SubjectDialog.Rename -> it.copy(dialog = d.copy(name = v, error = null))
                    else -> it
                }
            }
        }

    fun dismissDialog() = _state.update { if (it.busy) it else it.copy(dialog = null) }

    private fun dialogError(message: String) =
        _state.update {
            val d = it.dialog
            it.copy(
                busy = false,
                dialog =
                    when (d) {
                        is SubjectDialog.Add -> d.copy(error = message)
                        is SubjectDialog.Rename -> d.copy(error = message)
                        is SubjectDialog.DeleteSubject -> d.copy(error = message)
                        is SubjectDialog.DeleteMaterial -> d.copy(error = message)
                        null -> null
                    },
            )
        }

    fun submit() {
        val s = _state.value
        val d = s.dialog ?: return
        // loading: a reconcile reload is still running and must not race a new save.
        if (s.busy || s.loading) return
        if ((d is SubjectDialog.Add && !validName(d.name)) || (d is SubjectDialog.Rename && !validName(d.name))) return
        _state.update { it.copy(busy = true) }
        scope.launch {
            try {
                when (d) {
                    is SubjectDialog.Add -> {
                        val created = subjects.create(d.name.trim())
                        _state.update { it.copy(subjects = it.subjects + created, dialog = null, busy = false) }
                    }
                    is SubjectDialog.Rename -> {
                        val renamed = subjects.update(d.subjectId, name = d.name.trim())
                        _state.update {
                            it.copy(
                                subjects =
                                    it.subjects.map { s ->
                                        if (s.id ==
                                            d.subjectId
                                        ) {
                                            renamed
                                        } else {
                                            s
                                        }
                                    },
                                dialog = null,
                                busy = false,
                            )
                        }
                    }
                    is SubjectDialog.DeleteSubject -> {
                        subjects.delete(d.subjectId)
                        _state.update {
                            val wasOpen = it.openId == d.subjectId
                            it.copy(
                                subjects = it.subjects.filter { s -> s.id != d.subjectId },
                                openId = if (wasOpen) null else it.openId,
                                materials = if (wasOpen) emptyList() else it.materials,
                                dialog = null,
                                busy = false,
                            )
                        }
                    }
                    is SubjectDialog.DeleteMaterial -> {
                        materials.delete(d.materialId)
                        _state.update {
                            it.copy(
                                materials = it.materials.filter { m -> m.id != d.materialId },
                                subjects =
                                    it.subjects.map { s ->
                                        if (s.id == it.openId) s.copy(materialCount = (s.materialCount - 1).coerceAtLeast(0)) else s
                                    },
                                dialog = null,
                                busy = false,
                            )
                        }
                    }
                }
            } catch (e: ApiError.Conflict) {
                dialogError(e.detail)
                // A lost response may have saved the subject already; show it.
                if (d is SubjectDialog.Add) load()
            } catch (e: ApiError.NotFound) {
                if (d is SubjectDialog.DeleteMaterial) {
                    // Already gone on the server: same outcome as a successful delete.
                    _state.update {
                        it.copy(
                            materials = it.materials.filter { m -> m.id != d.materialId },
                            dialog = null,
                            busy = false,
                        )
                    }
                } else {
                    dialogError(e.detail)
                }
                load()
            } catch (_: ApiError) {
                dialogError(NETWORK_ERROR)
            }
        }
    }
}
