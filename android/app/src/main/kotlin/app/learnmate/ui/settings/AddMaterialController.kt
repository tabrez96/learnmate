package app.learnmate.ui.settings

import app.learnmate.data.api.ApiError
import app.learnmate.data.api.MaterialDto
import app.learnmate.data.api.SubjectDto
import app.learnmate.data.classroom.ClassroomAuthResult
import app.learnmate.data.materials.MaterialRepository
import app.learnmate.data.materials.UploadFile
import app.learnmate.data.subjects.SubjectRepository
import app.learnmate.ui.firstrun.NETWORK_ERROR
import app.learnmate.ui.material.S02Alert
import app.learnmate.ui.material.UploadRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val POLL_MS = 2_000L
private const val LINK_LIMIT = 2000

enum class SaveStep { Ignored, Closed, NeedsToken }

/** Holds the S09 add-material dialog logic; [onSubjectCreated] and [onClosed] tell the subjects list to refresh. */
class AddMaterialController(
    private val subjects: SubjectRepository,
    private val materials: MaterialRepository,
    private val scope: CoroutineScope,
    private val onSubjectCreated: () -> Unit,
    /** Called when the dialog closes; the id is the subject to show, or null when nothing was added. */
    private val onClosed: (Long?) -> Unit,
) {
    private val _state = MutableStateFlow(AddMaterialUiState())
    val state: StateFlow<AddMaterialUiState> = _state.asStateFlow()

    private var addedTo: Long? = null
    private var uploadKey = 0L

    /** Upload and polling jobs of the open dialog; cancelled when it closes, as nothing shows their rows any more. */
    private val jobs = mutableListOf<Job>()

    /** An empty [list] means the subjects are still loading (after a recreation), so the id is trusted until [setSubjects]. */
    fun open(
        subjectId: Long,
        list: List<SubjectDto>,
    ) {
        addedTo = null
        cancelJobs()
        _state.value =
            AddMaterialUiState(
                open = true,
                subjects = list,
                subjectId = subjectId.takeIf { id -> list.isEmpty() || list.any { it.id == id } },
            )
    }

    /** Gives a dialog restored while the subjects were loading its list; drops a subject that is gone. */
    fun setSubjects(list: List<SubjectDto>) {
        if (list.isEmpty()) return
        _state.update {
            if (!it.open) {
                it
            } else {
                it.copy(subjects = list, subjectId = it.subjectId?.takeIf { id -> list.any { s -> s.id == id } })
            }
        }
    }

    fun selectSubject(id: Long) =
        _state.update {
            if (!it.canChangeSubject || it.subjects.none { s -> s.id == id }) {
                it
            } else {
                it.copy(subjectId = id, classroomError = null, classroomBlocked = false, alert = null)
            }
        }

    fun startNewSubject() =
        _state.update {
            if (!it.canChangeSubject) it else it.copy(newSubject = NewSubjectForm(previousSubjectId = it.subjectId), subjectId = null)
        }

    fun setNewSubjectName(v: String) =
        _state.update {
            val form = it.newSubject
            if (form == null || form.busy) it else it.copy(newSubject = form.copy(name = v, error = null))
        }

    fun cancelNewSubject() =
        _state.update {
            val form = it.newSubject
            if (form == null || form.busy) it else it.copy(subjectId = form.previousSubjectId, newSubject = null)
        }

    fun saveNewSubject() {
        val form = _state.value.newSubject ?: return
        if (form.busy || !validName(form.name)) return
        _state.update { it.copy(newSubject = form.copy(busy = true)) }
        scope.launch {
            try {
                val created = subjects.create(form.name.trim())
                _state.update { it.copy(subjects = it.subjects + created, subjectId = created.id, newSubject = null) }
                onSubjectCreated()
            } catch (e: ApiError.Conflict) {
                setFormError(e.detail)
                onSubjectCreated() // the subject may exist already (a lost response), so refresh the list
            } catch (_: ApiError) {
                setFormError(NETWORK_ERROR)
            }
        }
    }

    private fun setFormError(message: String) =
        _state.update { s -> s.copy(newSubject = s.newSubject?.copy(error = message, busy = false)) }

    /** [subjectId] is the one saved when the picker opened; the dialog may have been recreated since. */
    fun upload(
        files: List<UploadFile>,
        subjectId: Long?,
    ) {
        val s = _state.value
        if (files.isEmpty() || !s.open || subjectId == null) return
        if (s.subjects.isNotEmpty() && s.subjects.none { it.id == subjectId }) return
        for (file in files) {
            val row = UploadRow(++uploadKey, subjectId, file.name, file.mimeType)
            _state.update { it.copy(uploads = it.uploads + row, alert = null) }
            jobs += scope.launch { send(row.key, subjectId, file) }
        }
    }

    private fun setRow(
        key: Long,
        change: (UploadRow) -> UploadRow,
    ) = _state.update { s -> s.copy(uploads = s.uploads.map { if (it.key == key) change(it) else it }) }

    private fun dropRow(key: Long) = _state.update { s -> s.copy(uploads = s.uploads.filterNot { it.key == key }) }

    private suspend fun send(
        key: Long,
        subjectId: Long,
        file: UploadFile,
    ) {
        val m =
            try {
                materials.upload(subjectId, listOf(file))
            } catch (e: ApiError.BudgetReached) {
                _state.update { s -> s.copy(uploads = s.uploads.filterNot { it.key == key }, alert = S02Alert.Budget(e.detail)) }
                return
            } catch (_: ApiError.Network) {
                setRow(key) { it.copy(rejected = "Couldn't upload. Check the connection and try again.") }
                return
            } catch (e: ApiError) {
                setRow(key) { it.copy(rejected = e.message ?: "Couldn't upload this file.") }
                return
            }
        addedTo = subjectId
        setRow(key) { it.copy(material = m) }
        follow(key, m)
    }

    /** Polls a material the server is still reading. */
    private suspend fun follow(
        key: Long,
        first: MaterialDto,
    ) {
        var m = first
        while (m.status == "reading") {
            delay(POLL_MS)
            m =
                try {
                    materials.get(m.id)
                } catch (_: ApiError.NotFound) {
                    dropRow(key)
                    return
                } catch (_: ApiError) {
                    continue // a dropped poll just waits for the next one
                }
            setRow(key) { it.copy(material = m) }
        }
    }

    fun setLink(text: String) = _state.update { it.copy(link = text.take(LINK_LIMIT), classroomError = null, classroomBlocked = false) }

    fun save(): SaveStep {
        val s = _state.value
        if (!s.canSave) return SaveStep.Ignored
        if (s.link.isBlank()) {
            close()
            return SaveStep.Closed
        }
        _state.update { it.copy(saving = true, classroomError = null, classroomBlocked = false, alert = null) }
        return SaveStep.NeedsToken
    }

    /** The token is only a parameter here: it is never put in state, a field or a log. */
    fun onClassroomAuth(
        result: ClassroomAuthResult,
        link: String,
        subjectId: Long,
    ) {
        // A recreated dialog starts idle, so show the pending request as busy before using the result.
        _state.update { it.copy(saving = true, link = link) }
        if (result !is ClassroomAuthResult.Granted) {
            _state.update { it.copy(saving = false, classroomBlocked = true) }
            return
        }
        scope.launch {
            try {
                materials.addFromClassroom(subjectId, link, result.accessToken)
            } catch (e: ApiError.BudgetReached) {
                failed { it.copy(alert = S02Alert.Budget(e.detail)) }
                return@launch
            } catch (e: ApiError.Server) {
                // 403 also covers one unreadable post or Drive file, so show the server's message.
                failed { it.copy(classroomError = e.detail) }
                return@launch
            } catch (_: ApiError.Network) {
                failed { it.copy(classroomError = "Couldn't reach the server. Check the connection and try again.") }
                return@launch
            } catch (e: ApiError) {
                failed { it.copy(classroomError = e.message ?: "Couldn't add this link. Try again.") }
                return@launch
            }
            addedTo = subjectId
            close()
        }
    }

    private fun failed(change: (AddMaterialUiState) -> AddMaterialUiState) = _state.update { change(it.copy(saving = false)) }

    fun dismiss() {
        val s = _state.value
        when {
            s.newSubject != null -> cancelNewSubject()
            s.saving || s.sending -> Unit
            else -> close()
        }
    }

    private fun cancelJobs() {
        jobs.forEach { it.cancel() }
        jobs.clear()
    }

    private fun close() {
        cancelJobs()
        _state.value = AddMaterialUiState()
        onClosed(addedTo)
    }
}
