package app.learnmate.ui.material

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import app.learnmate.data.api.ChapterDto
import app.learnmate.data.api.MaterialDto
import app.learnmate.data.api.SubjectDto
import app.learnmate.domain.parseServerInstant

enum class S02Mode { Learn, TestOnly, Recap }

/** One chapter shown in Test only or Recap, with the material it comes from. */
data class ChapterChoice(
    val chapter: ChapterDto,
    val material: MaterialDto,
)

const val RECAP_QUESTIONS = 5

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
    val uploads: List<UploadRow> = emptyList(),
    val classroomLink: String = "",
    /** Signing in to Google or sending the link; the field is read-only meanwhile. */
    val classroomBusy: Boolean = false,
    /** The server's message for a link it refused; error tone under the field. */
    val classroomError: String? = null,
    /** Google or the school refused access: S02's error state with the upload fallback. */
    val classroomBlocked: Boolean = false,
    val addSubjectOpen: Boolean = false,
    val addSubjectName: String = "",
    val addSubjectError: String? = null,
    val addingSubject: Boolean = false,
    val continuing: Boolean = false,
    val alert: S02Alert? = null,
    val mode: S02Mode = S02Mode.Learn,
    val testChapterIds: Set<Long> = emptySet(),
    val recapChapterId: Long? = null,
    val questionCount: Int = 10,
)

/** One picked file on S02, from sending until the server has read it (or not). */
data class UploadRow(
    /** Local and increasing; the row keeps it after the server answers. */
    val key: Long,
    val subjectId: Long,
    val fileName: String,
    val mimeType: String,
    /** Null while the file is being sent. */
    val material: MaterialDto? = null,
    /** The server refused the file (413/415/422) or the network failed; shown as is. */
    val rejected: String? = null,
    /** Added from a Classroom link; the row is only created once the server accepted the link, so it is never [rejected]. */
    val classroom: Boolean = false,
)

const val CLASSROOM_BLOCKED =
    "Your school doesn't allow Learnmate to open Classroom. Download the file from Classroom and add it above instead."
const val CLASSROOM_ROW_NAME = "Google Classroom link"

val UploadRow.failed get() = rejected != null || material?.status == "failed"
val UploadRow.ready get() = material?.status == "ready"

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

val TodaysMaterialUiState.visibleUploads get() = uploads.filter { it.subjectId == selectedSubjectId }

/** Ticked material that can be studied now. */
val TodaysMaterialUiState.checkedReadyIds: List<Long>
    get() = materials.filter { it.status == "ready" && it.id in checkedMaterialIds }.map { it.id }

/** Test only: ready materials (server order) that have chapters, each with its chapters by position. */
val TodaysMaterialUiState.testGroups: List<Pair<MaterialDto, List<ChapterDto>>>
    get() =
        materials
            .filter { it.status == "ready" && it.chapters.isNotEmpty() }
            .map { it to it.chapters.sortedBy { c -> c.position } }

/** Recap: chapters of ready materials that have a last result, most recently studied first. */
val TodaysMaterialUiState.recapChoices: List<ChapterChoice>
    get() =
        materials
            .filter { it.status == "ready" }
            .flatMap { m -> m.chapters.filter { it.lastResult != null }.map { ChapterChoice(it, m) } }
            .sortedWith(
                compareByDescending<ChapterChoice> { parseServerInstant(it.chapter.lastResult!!.at) }.thenBy { it.chapter.id },
            )

/** The recap chapter with the lowest last score; ties go to the one studied longest ago, then the lower id. */
val TodaysMaterialUiState.recapSuggestion: ChapterChoice?
    get() =
        recapChoices.minWithOrNull(
            compareBy<ChapterChoice> { it.chapter.lastResult!!.scorePct }
                .thenBy { parseServerInstant(it.chapter.lastResult!!.at) }
                .thenBy { it.chapter.id },
        )

/** Picked test-only chapters that are still listed, in display order. */
val TodaysMaterialUiState.pickedTestChapters: List<ChapterDto>
    get() = testGroups.flatMap { it.second }.filter { it.id in testChapterIds }

val TodaysMaterialUiState.pickedRecapChapter: ChapterChoice?
    get() = recapChoices.firstOrNull { it.chapter.id == recapChapterId }

/** True when the Test only / Recap list would be empty. */
val TodaysMaterialUiState.nothingToTest: Boolean
    get() =
        when (mode) {
            S02Mode.TestOnly -> testGroups.isEmpty()
            S02Mode.Recap -> recapChoices.isEmpty()
            S02Mode.Learn -> false
        }

val TodaysMaterialUiState.canContinue: Boolean
    get() =
        selectedSubjectId != null &&
            !continuing &&
            when (mode) {
                S02Mode.Learn -> checkedReadyIds.isNotEmpty()
                S02Mode.TestOnly -> pickedTestChapters.isNotEmpty()
                S02Mode.Recap -> pickedRecapChapter != null
            }

fun titleFor(childName: String?) = "What should ${childName ?: "we"} learn today?"

/** Title and subtitle for the mode. */
fun headerFor(
    mode: S02Mode,
    childName: String?,
): Pair<String, String> =
    when (mode) {
        S02Mode.Learn -> titleFor(childName) to "Pick a subject, then its material. You can add something new too."
        S02Mode.TestOnly ->
            (if (childName != null) "Which chapters should $childName be tested on?" else "Which chapters should be tested?") to
                "Test only: no lesson today, just a test on the chapters you pick."
        S02Mode.Recap ->
            "Recap an earlier chapter" to
                (
                    if (childName != null) {
                        "No new material today. $childName revises a chapter and finishes with a test."
                    } else {
                        "No new material today. Revise a chapter and finish with a test."
                    }
                )
    }

private val Bold = SpanStyle(fontWeight = FontWeight.Bold)

fun testOnlySummary(
    questionCount: Int,
    subjectName: String,
    chapterNames: List<String>,
): AnnotatedString =
    if (chapterNames.isEmpty()) {
        AnnotatedString("Pick at least one chapter for a $questionCount-question $subjectName test.")
    } else {
        buildAnnotatedString {
            append("A $questionCount-question $subjectName test on ")
            chapterNames.forEachIndexed { i, name ->
                if (i > 0) append(if (i == chapterNames.lastIndex) " and " else ", ")
                withStyle(Bold) { append(name) }
            }
            append(". The grade goes to Telegram.")
        }
    }

fun recapSummary(chapterName: String?): AnnotatedString =
    if (chapterName == null) {
        AnnotatedString("Pick a chapter to recap.")
    } else {
        buildAnnotatedString {
            append("A short recap lesson on ")
            withStyle(Bold) { append(chapterName) }
            append(", then a $RECAP_QUESTIONS-question test.")
        }
    }
