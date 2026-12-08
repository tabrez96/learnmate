package app.learnmate.ui.settings

import app.learnmate.data.api.MaterialDto
import app.learnmate.data.api.SubjectDto
import app.learnmate.domain.gradeBand
import app.learnmate.domain.parseServerInstant

const val NO_SUBJECTS = "Add a subject, like Science or Maths, then add its notes."
const val NO_MATERIAL = "No material yet."
const val DELETE_SUBJECT_BODY = "Its material is deleted. Past grades are kept."
const val DELETE_MATERIAL_BODY = "This removes it from the subject. Past grades are kept."
const val MATERIALS_FAILED = "Couldn't load this subject's material."
const val SUBJECTS_INTRO = "Each subject holds its own material. Sessions start by picking a subject."

sealed interface SubjectDialog {
    val error: String?

    data class Add(
        val name: String = "",
        override val error: String? = null,
    ) : SubjectDialog

    data class Rename(
        val subjectId: Long,
        val name: String,
        override val error: String? = null,
    ) : SubjectDialog

    data class DeleteSubject(
        val subjectId: Long,
        val subjectName: String,
        override val error: String? = null,
    ) : SubjectDialog

    data class DeleteMaterial(
        val materialId: Long,
        val title: String,
        override val error: String? = null,
    ) : SubjectDialog
}

data class SubjectsUiState(
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val subjects: List<SubjectDto> = emptyList(),
    /** The one open subject, or null when all are closed. */
    val openId: Long? = null,
    /** Materials of [openId], newest first. */
    val materials: List<MaterialDto> = emptyList(),
    val materialsLoading: Boolean = false,
    val materialsFailed: Boolean = false,
    val busy: Boolean = false,
    val dialog: SubjectDialog? = null,
)

fun subjectSummary(
    materialCount: Int,
    averagePct: Int?,
    latestStatus: String?,
): String {
    val count =
        when (materialCount) {
            0 -> "No material yet"
            1 -> "1 material"
            else -> "$materialCount materials"
        }
    return when {
        averagePct != null -> {
            val pct = averagePct.coerceIn(0, 100)
            "$count · average $pct% ${gradeBand(pct).name}"
        }
        latestStatus == "missed" -> "$count · last test missed"
        else -> count
    }
}

fun newestFirst(list: List<MaterialDto>): List<MaterialDto> =
    list.sortedWith(compareByDescending<MaterialDto> { parseServerInstant(it.createdAt) }.thenByDescending { it.id })

fun SubjectDialog.title(): String =
    when (this) {
        is SubjectDialog.Add -> "Add a subject"
        is SubjectDialog.Rename -> "Rename subject"
        is SubjectDialog.DeleteSubject -> "Delete $subjectName?"
        is SubjectDialog.DeleteMaterial -> "Delete this material?"
    }

fun validName(name: String) = name.trim().length in 1..100
