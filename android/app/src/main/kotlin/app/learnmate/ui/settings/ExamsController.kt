package app.learnmate.ui.settings

import app.learnmate.data.api.ApiError
import app.learnmate.data.api.ExamDto
import app.learnmate.data.exams.ExamRepository
import app.learnmate.ui.firstrun.NETWORK_ERROR
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Holds the S09 exam dates logic; the section only draws [state] and forwards taps. */
class ExamsController(
    private val exams: ExamRepository,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(ExamsUiState())
    val state: StateFlow<ExamsUiState> = _state.asStateFlow()

    // Only the newest load may apply its result; an older snapshot must not undo a save or a delete.
    private var loadGen = 0

    fun load() {
        val gen = ++loadGen
        _state.update { it.copy(loading = true, loadFailed = false) }
        scope.launch {
            try {
                val list = exams.list()
                if (gen == loadGen) _state.update { it.copy(loading = false, loadFailed = false, exams = list) }
            } catch (_: ApiError) {
                if (gen == loadGen) _state.update { it.copy(loading = false, loadFailed = true) }
            }
        }
    }

    // After a failed load the local list may be incomplete; "Try again" is the way back.
    fun openAdd() = _state.update { if (it.loading || it.loadFailed) it else it.copy(dialog = ExamDialog.Edit()) }

    fun openEdit(id: Long) {
        val e = _state.value.exams.firstOrNull { it.id == id } ?: return
        _state.update { it.copy(dialog = ExamDialog.Edit(id, e.subjectId, e.name.orEmpty(), LocalDate.parse(e.date))) }
    }

    private fun edit(change: (ExamDialog.Edit) -> ExamDialog.Edit) =
        _state.update {
            val d = it.dialog
            if (it.busy || d !is ExamDialog.Edit) it else it.copy(dialog = change(d).copy(error = null))
        }

    fun setSubject(id: Long) = edit { it.copy(subjectId = id) }

    fun setName(v: String) = edit { it.copy(name = v.take(EXAM_NAME_MAX)) }

    fun setDate(d: LocalDate) = edit { it.copy(date = d) }

    fun openRemove() =
        _state.update {
            val d = it.dialog
            val exam = if (d is ExamDialog.Edit && d.examId != null) it.exams.firstOrNull { e -> e.id == d.examId } else null
            if (d is ExamDialog.Edit && exam != null) {
                it.copy(dialog = ExamDialog.ConfirmRemove(exam.id, examTitle(exam.subjectName, exam.name), d))
            } else {
                it
            }
        }

    fun cancelRemove() =
        _state.update {
            val d = it.dialog
            if (it.busy || d !is ExamDialog.ConfirmRemove) it else it.copy(dialog = d.back)
        }

    fun dismissDialog() = _state.update { if (it.busy) it else it.copy(dialog = null) }

    private fun dialogError(message: String) =
        _state.update {
            val d = it.dialog
            it.copy(
                busy = false,
                dialog =
                    when (d) {
                        is ExamDialog.Edit -> d.copy(error = message)
                        is ExamDialog.ConfirmRemove -> d.copy(error = message)
                        null -> null
                    },
            )
        }

    private fun saved(exam: ExamDto) =
        _state.update {
            val replaced = it.exams.any { e -> e.id == exam.id }
            it.copy(
                exams = if (replaced) it.exams.map { e -> if (e.id == exam.id) exam else e } else it.exams + exam,
                dialog = null,
                busy = false,
            )
        }

    private fun removed(id: Long) = _state.update { it.copy(exams = it.exams.filter { e -> e.id != id }, dialog = null, busy = false) }

    fun submit() {
        val s = _state.value
        val d = s.dialog ?: return
        // loading: a reconcile reload is still running and must not race a new save.
        if (s.busy || s.loading) return
        if (d is ExamDialog.Edit && !d.canSave()) return
        _state.update { it.copy(busy = true) }
        scope.launch {
            try {
                when (d) {
                    is ExamDialog.Edit ->
                        if (d.examId == null) {
                            saved(exams.create(d.subjectId!!, d.date!!, d.name.trim().ifEmpty { null }))
                        } else {
                            // Always send the name so clearing it works.
                            saved(exams.update(d.examId, d.subjectId, d.date, d.name.trim()))
                        }
                    is ExamDialog.ConfirmRemove -> {
                        exams.delete(d.examId)
                        removed(d.examId)
                    }
                }
            } catch (e: ApiError.Conflict) {
                dialogError(e.detail)
                // A lost response may have saved the exam already; show it.
                if (d is ExamDialog.Edit && d.examId == null) load()
            } catch (e: ApiError.Invalid) {
                dialogError(e.detail)
            } catch (e: ApiError.NotFound) {
                if (d is ExamDialog.ConfirmRemove) removed(d.examId) else dialogError(e.detail)
                load()
            } catch (_: ApiError) {
                dialogError(NETWORK_ERROR)
            }
        }
    }
}
