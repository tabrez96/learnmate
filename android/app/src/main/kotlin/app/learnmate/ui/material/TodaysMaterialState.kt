package app.learnmate.ui.material

import app.learnmate.data.api.MaterialDto
import app.learnmate.data.api.SubjectDto

data class TodaysMaterialUiState(
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val childName: String? = null,
    val subjects: List<SubjectDto> = emptyList(),
    val selectedSubjectId: Long? = null,
    /** Only the picked subject's material, newest first as the server returns it. */
    val materials: List<MaterialDto> = emptyList(),
    val materialsLoading: Boolean = false,
    val materialsFailed: Boolean = false,
    val checkedMaterialIds: Set<Long> = emptySet(),
    val chaptersText: String = "",
    val addSubjectOpen: Boolean = false,
    val addSubjectName: String = "",
    val addSubjectError: String? = null,
    val addingSubject: Boolean = false,
    val continuing: Boolean = false,
    val alert: S02Alert? = null,
)

sealed interface S02Alert {
    /** Warning tone, titled "AI budget reached". */
    data class Budget(
        val message: String,
    ) : S02Alert

    /** Error tone. */
    data class Failed(
        val message: String,
    ) : S02Alert
}

val TodaysMaterialUiState.selectedSubject: SubjectDto?
    get() = subjects.firstOrNull { it.id == selectedSubjectId }

/** Ticked material that can be studied now. */
val TodaysMaterialUiState.checkedReadyIds: List<Long>
    get() = materials.filter { it.status == "ready" && it.id in checkedMaterialIds }.map { it.id }

val TodaysMaterialUiState.canContinue: Boolean
    get() = selectedSubjectId != null && !continuing && checkedReadyIds.isNotEmpty()

fun titleFor(childName: String?) = "What should ${childName ?: "we"} learn today?"
