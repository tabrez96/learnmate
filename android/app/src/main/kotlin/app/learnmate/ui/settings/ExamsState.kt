package app.learnmate.ui.settings

import app.learnmate.data.api.ExamDto
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

const val NO_EXAMS = "No exams added. Add one to get surprise tests before it."
const val EXAMS_INTRO = "Surprise tests appear in the week before each exam."
const val REMOVE_EXAM_BODY = "Surprise tests for it stop. Past grades are kept."
const val EXAMS_FAILED = "Couldn't load exam dates."
const val EXAM_NAME_MAX = 60

sealed interface ExamDialog {
    val error: String?

    /** [examId] null = adding. */
    data class Edit(
        val examId: Long? = null,
        val subjectId: Long? = null,
        val name: String = "",
        val date: LocalDate? = null,
        override val error: String? = null,
    ) : ExamDialog

    data class ConfirmRemove(
        val examId: Long,
        val title: String,
        /** The edit dialog to go back to on Cancel. */
        val back: Edit,
        override val error: String? = null,
    ) : ExamDialog
}

data class ExamsUiState(
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val exams: List<ExamDto> = emptyList(),
    val busy: Boolean = false,
    val dialog: ExamDialog? = null,
)

fun examTitle(
    subjectName: String,
    name: String?,
): String {
    val n = name?.trim().orEmpty()
    return when {
        n.isEmpty() -> "$subjectName exam"
        n.equals(subjectName, ignoreCase = true) ||
            (n.startsWith(subjectName, ignoreCase = true) && n[subjectName.length].isWhitespace()) -> n
        else -> "$subjectName $n"
    }
}

fun examDateLine(
    date: LocalDate,
    today: LocalDate,
): String {
    val pattern = if (date.year == today.year) "EEEE d MMMM" else "EEEE d MMMM yyyy"
    return date.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))
}

/** Past exams are hidden: the server rejects saving them anyway. */
fun upcomingExams(
    list: List<ExamDto>,
    today: LocalDate,
): List<ExamDto> =
    list
        .filter { LocalDate.parse(it.date) >= today }
        .sortedWith(compareBy<ExamDto> { LocalDate.parse(it.date) }.thenBy { it.id })

fun ExamDialog.Edit.canSave(): Boolean = subjectId != null && date != null && name.trim().length <= EXAM_NAME_MAX

fun ExamDialog.title(): String =
    when (this) {
        is ExamDialog.Edit -> if (examId == null) "Add exam" else "Edit exam"
        is ExamDialog.ConfirmRemove -> "Remove $title?"
    }
