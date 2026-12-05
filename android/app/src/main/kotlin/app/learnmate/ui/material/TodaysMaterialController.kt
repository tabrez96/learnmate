package app.learnmate.ui.material

import app.learnmate.data.api.ApiError
import app.learnmate.data.api.MaterialDto
import app.learnmate.data.api.SessionRequestDto
import app.learnmate.data.classroom.ClassroomAuthResult
import app.learnmate.data.family.FamilyRepository
import app.learnmate.data.materials.MaterialRepository
import app.learnmate.data.materials.UploadFile
import app.learnmate.data.session.SessionRepository
import app.learnmate.data.subjects.SubjectRepository
import app.learnmate.ui.handover.HandOverDraft
import app.learnmate.ui.handover.HandOverDrafts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime

private const val CHAPTERS_LIMIT = 2000
private const val LINK_LIMIT = 2000
private val QUESTION_COUNTS = listOf(5, 10, 15)
private const val POLL_MS = 2_000L

/** Holds the S02 logic; the screen only draws [state] and forwards taps. */
class TodaysMaterialController(
    private val subjects: SubjectRepository,
    private val materials: MaterialRepository,
    private val sessions: SessionRepository,
    private val family: FamilyRepository,
    private val scope: CoroutineScope,
    private val drafts: HandOverDrafts = HandOverDrafts(),
    private val now: () -> ZonedDateTime = ZonedDateTime::now,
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
                val queued = pendingUploads.toList().also { pendingUploads.clear() }
                val queuedLinks = pendingLinks.toList().also { pendingLinks.clear() }
                val wanted =
                    (queued.map { it.subjectId } + queuedLinks.map { it.subjectId })
                        .firstNotNullOfOrNull { id -> id?.takeIf { list.any { s -> s.id == id } } }
                val current = _state.value.selectedSubjectId
                val picked = wanted ?: current?.takeIf { id -> list.any { it.id == id } } ?: list.firstOrNull()?.id
                val restored = queued.firstOrNull()?.chapters
                _state.update {
                    it.copy(
                        loading = false,
                        childName = childName,
                        subjects = list,
                        selectedSubjectId = picked,
                        chaptersText = restored?.take(CHAPTERS_LIMIT) ?: it.chaptersText,
                    )
                }
                if (picked != null) loadMaterials(picked)
                queued.forEach { upload(it.files, it.subjectId, it.chapters) }
                queuedLinks.forEach { addClassroom(it.link, it.accessToken, it.subjectId, it.chapters) }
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
                // Uploads that turned ready while another subject was picked start ticked.
                checkedMaterialIds =
                    it.uploads
                        .filter { u -> u.ready && u.subjectId == id }
                        .mapNotNull { u -> u.material?.id }
                        .toSet(),
                testChapterIds = emptySet(),
                recapChapterId = null,
                materials = emptyList(),
                materialsFailed = false,
                classroomError = null,
                classroomBlocked = false,
                alert = null,
            )
        }
        loadMaterials(id)
    }

    fun setMode(mode: S02Mode) = _state.update { it.copy(mode = mode, alert = null) }

    fun toggleChapter(id: Long) {
        _state.update { s ->
            if (s.testGroups.none { (_, chapters) -> chapters.any { it.id == id } }) {
                s
            } else {
                val picked = if (id in s.testChapterIds) s.testChapterIds - id else s.testChapterIds + id
                s.copy(testChapterIds = picked, alert = null)
            }
        }
    }

    fun pickRecapChapter(id: Long) {
        _state.update { s -> if (s.recapChoices.none { it.chapter.id == id }) s else s.copy(recapChapterId = id, alert = null) }
    }

    fun setQuestionCount(n: Int) {
        if (n in QUESTION_COUNTS) _state.update { it.copy(questionCount = n) }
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
                        // Uploads that turned ready while this request was out may be missing from it.
                        val readyIds = it.uploads.filter { u -> u.ready && u.subjectId == id }.mapNotNull { u -> u.material }
                        val kept = readyIds.reversed() + list.filterNot { m -> readyIds.any { r -> r.id == m.id } }
                        it.copy(materials = kept, materialsLoading = false)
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

    fun setChapters(text: String) = _state.update { it.copy(chaptersText = text.take(CHAPTERS_LIMIT)) }

    private var uploadKey = 0L

    private class PendingUpload(
        val files: List<UploadFile>,
        val subjectId: Long?,
        val chapters: String?,
    )

    private val pendingUploads = mutableListOf<PendingUpload>()

    /**
     * Sends each file on its own, with the chapters text as it is now.
     * [subjectId] and [chapters] carry the context saved when the picker opened (it may have been recreated since);
     * without them the picked subject and current text are used. Before the subjects load, the files are queued.
     */
    fun upload(
        files: List<UploadFile>,
        subjectId: Long? = null,
        chapters: String? = null,
    ) {
        if (files.isEmpty()) return
        val s = _state.value
        if (s.subjects.isEmpty()) {
            if (subjectId != null) pendingUploads += PendingUpload(files, subjectId, chapters)
            return
        }
        val target = subjectId?.takeIf { id -> s.subjects.any { it.id == id } } ?: s.selectedSubjectId ?: return
        start(files, target, chapters ?: s.chaptersText)
    }

    fun showError(message: String) = _state.update { it.copy(alert = S02Alert.Failed(message)) }

    private fun start(
        files: List<UploadFile>,
        subjectId: Long,
        chapters: String,
    ) {
        for (file in files) {
            val row = UploadRow(++uploadKey, subjectId, file.name, file.mimeType)
            _state.update { it.copy(uploads = it.uploads + row, alert = null) }
            scope.launch { send(row.key, subjectId, file, chapters) }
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
        chapters: String,
    ) {
        var m =
            try {
                materials.upload(subjectId, listOf(file), chapters = chapters)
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
        setRow(key) { it.copy(material = m) }
        follow(key, m)
    }

    /** Polls a material the server is still reading and ticks it when ready. */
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
        if (m.status == "ready") onReady(m)
    }

    fun setClassroomLink(text: String) =
        _state.update { it.copy(classroomLink = text.take(LINK_LIMIT), classroomError = null, classroomBlocked = false) }

    /** True when the link may be sent now; the screen then asks Google for a token. */
    fun startClassroom(): Boolean {
        val s = _state.value
        if (s.classroomBusy || s.classroomLink.isBlank() || s.selectedSubjectId == null) return false
        _state.update { it.copy(classroomBusy = true, classroomError = null, classroomBlocked = false, alert = null) }
        return true
    }

    fun onClassroomAuth(
        result: ClassroomAuthResult,
        link: String,
        subjectId: Long?,
        chapters: String?,
    ) {
        if (result is ClassroomAuthResult.Granted) {
            addClassroom(link, result.accessToken, subjectId, chapters)
        } else {
            _state.update { it.copy(classroomBusy = false, classroomBlocked = true) }
        }
    }

    // Plain class, not a data class, so the token never prints.
    private class PendingLink(
        val link: String,
        val accessToken: String,
        val subjectId: Long?,
        val chapters: String?,
    )

    private val pendingLinks = mutableListOf<PendingLink>()

    private fun classroomFailed(change: (TodaysMaterialUiState) -> TodaysMaterialUiState) =
        _state.update { change(it.copy(classroomBusy = false)) }

    private fun addClassroom(
        link: String,
        accessToken: String,
        subjectId: Long?,
        chapters: String?,
    ) {
        val s = _state.value
        if (s.subjects.isEmpty()) {
            if (subjectId != null) pendingLinks += PendingLink(link, accessToken, subjectId, chapters)
            return
        }
        val target = subjectId?.takeIf { id -> s.subjects.any { it.id == id } } ?: s.selectedSubjectId
        if (target == null) {
            classroomFailed { it }
            return
        }
        _state.update { it.copy(classroomBusy = true) }
        scope.launch {
            val m =
                try {
                    materials.addFromClassroom(target, link, accessToken, chapters = chapters ?: _state.value.chaptersText)
                } catch (e: ApiError.BudgetReached) {
                    classroomFailed { it.copy(alert = S02Alert.Budget(e.detail)) }
                    return@launch
                } catch (e: ApiError.Server) {
                    // 403 (classroom_access_denied) also covers one unreadable post or Drive file, so show the
                    // server's message; only a refused sign-in shows the school warning.
                    classroomFailed { it.copy(classroomError = e.detail) }
                    return@launch
                } catch (_: ApiError.Network) {
                    classroomFailed { it.copy(classroomError = "Couldn't reach the server. Check the connection and try again.") }
                    return@launch
                } catch (e: ApiError) {
                    classroomFailed { it.copy(classroomError = e.message ?: "Couldn't add this link. Try again.") }
                    return@launch
                }
            val row = UploadRow(++uploadKey, target, CLASSROOM_ROW_NAME, "", material = m, classroom = true)
            _state.update { it.copy(uploads = it.uploads + row, classroomBusy = false, classroomLink = "", classroomError = null) }
            follow(row.key, m)
        }
    }

    private fun onReady(m: MaterialDto) =
        _state.update { s ->
            val counted = s.subjects.map { if (it.id == m.subjectId) it.copy(materialCount = it.materialCount + 1) else it }
            if (m.subjectId == s.selectedSubjectId) {
                s.copy(
                    subjects = counted,
                    materials = listOf(m) + s.materials.filterNot { it.id == m.id },
                    checkedMaterialIds = s.checkedMaterialIds + m.id,
                )
            } else {
                s.copy(subjects = counted)
            }
        }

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
                    val dto =
                        sessions.create(
                            when (s.mode) {
                                S02Mode.Learn ->
                                    SessionRequestDto(
                                        subjectId = subjectId,
                                        type = "learn",
                                        materialIds = s.checkedReadyIds.sorted(),
                                        chapterIds = emptyList(),
                                        questionCount = s.questionCount,
                                    )
                                S02Mode.TestOnly ->
                                    SessionRequestDto(
                                        subjectId = subjectId,
                                        type = "test_only",
                                        materialIds = emptyList(),
                                        chapterIds = s.pickedTestChapters.map { it.id }.sorted(),
                                        questionCount = s.questionCount,
                                    )
                                S02Mode.Recap ->
                                    SessionRequestDto(
                                        subjectId = subjectId,
                                        type = "recap",
                                        materialIds = emptyList(),
                                        chapterIds = listOf(s.pickedRecapChapter!!.chapter.id),
                                        questionCount = RECAP_QUESTIONS,
                                    )
                            },
                        )
                    drafts.put(
                        HandOverDraft(
                            sessionId = dto.id,
                            pin = dto.pin,
                            pinMadeAt = now(),
                            childName = s.childName,
                            subjectName = s.selectedSubject?.name ?: "",
                            type = dto.type,
                            questionCount = dto.questionCount,
                            scopeLine = scopeLineFor(s),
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

private fun scopeLineFor(s: TodaysMaterialUiState): String =
    when (s.mode) {
        S02Mode.Learn -> s.materials.filter { it.id in s.checkedReadyIds }.joinToString(", ") { it.title }
        S02Mode.TestOnly -> s.pickedTestChapters.joinToString(", ") { it.name }
        S02Mode.Recap -> "Recap: " + s.pickedRecapChapter!!.chapter.name
    }
