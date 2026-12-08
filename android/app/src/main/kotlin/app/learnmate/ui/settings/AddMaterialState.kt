package app.learnmate.ui.settings

import app.learnmate.data.api.SubjectDto
import app.learnmate.ui.material.S02Alert
import app.learnmate.ui.material.UploadRow

const val NEW_SUBJECT = "+ New subject"
const val PICK_SUBJECT = "Pick a subject"

data class NewSubjectForm(
    val name: String = "",
    val error: String? = null,
    val busy: Boolean = false,
    /** Restored when the form is cancelled. */
    val previousSubjectId: Long?,
)

data class AddMaterialUiState(
    val open: Boolean = false,
    val subjects: List<SubjectDto> = emptyList(),
    val subjectId: Long? = null,
    val uploads: List<UploadRow> = emptyList(),
    val link: String = "",
    /** The Classroom link is being authorized or sent. */
    val saving: Boolean = false,
    val classroomError: String? = null,
    val classroomBlocked: Boolean = false,
    val alert: S02Alert? = null,
    val newSubject: NewSubjectForm? = null,
)

val AddMaterialUiState.subject: SubjectDto?
    get() = subjects.firstOrNull { it.id == subjectId }

/** A file is still being sent to the server. */
val AddMaterialUiState.sending: Boolean
    get() = uploads.any { it.material == null && it.rejected == null }

val AddMaterialUiState.canSave: Boolean
    get() = subjectId != null && subject != null && !saving && !sending && newSubject == null

val AddMaterialUiState.canPick: Boolean
    get() = subjectId != null && !saving && newSubject == null

val AddMaterialUiState.canChangeSubject: Boolean
    get() = uploads.isEmpty() && !saving

fun AddMaterialUiState.title(): String =
    when {
        newSubject != null -> "Add a subject"
        subject != null -> "Add ${subject?.name} material"
        else -> "Add material"
    }

fun AddMaterialUiState.saveLabel(): String = subject?.let { "Add to ${it.name}" } ?: "Add material"

fun AddMaterialUiState.footer(): String? = subject?.let { "It shows up under ${it.name} when you start a session." }
