package app.learnmate.ui.material

import app.learnmate.data.api.GradeDto
import app.learnmate.data.api.LastResultDto
import app.learnmate.data.api.MaterialDto
import app.learnmate.data.api.SubjectDto
import java.time.ZoneOffset
import java.time.ZonedDateTime

/** A Tuesday; "Added Sunday" is two days earlier. */
val NOW: ZonedDateTime = ZonedDateTime.of(2026, 11, 17, 20, 0, 0, 0, ZoneOffset.UTC)

const val PDF = "application/pdf"
const val PNG = "image/png"

fun sampleSubjects() =
    listOf(
        SubjectDto(1, "Science", "flask", 3, GradeDto("done", 82, "B", "2026-11-15T18:40:00")),
        SubjectDto(2, "Maths", "calculator", 2, GradeDto("done", 78, "C", "2026-11-14T18:40:00")),
        SubjectDto(3, "History", "landmark", 1, GradeDto("missed", null, null, "2026-11-13T18:40:00")),
        SubjectDto(4, "English", "book-open", 1, GradeDto("done", 85, "B", "2026-11-12T18:40:00")),
        SubjectDto(5, "Geography", "globe", 0),
    )

fun sampleMaterials(subjectId: Long = 1) =
    listOf(
        MaterialDto(
            11,
            subjectId,
            "Science notes, chapter 4: Photosynthesis",
            "upload",
            "ready",
            pagesTotal = 6,
            fileTypes = listOf(PDF),
            createdAt = "2026-11-15T09:00:00",
        ),
        MaterialDto(
            12,
            subjectId,
            "Worksheet: Cells and tissues",
            "upload",
            "ready",
            fileTypes = listOf(PNG, PNG, PNG),
            createdAt = "2026-10-28T09:00:00",
            lastResult = LastResultDto(92, "A", "2026-10-30T10:00:00"),
        ),
        MaterialDto(
            13,
            subjectId,
            "Google Classroom: 7B Science",
            "classroom",
            "ready",
            createdAt = "2026-11-02T09:00:00",
            lastResult = LastResultDto(74, "C", "2026-11-04T10:00:00"),
        ),
    )

fun readingUpload() =
    UploadRow(
        1,
        1,
        "IMG_2041.jpg",
        "image/jpeg",
        MaterialDto(31, 1, "IMG_2041.jpg", "upload", "reading", pagesRead = 2, pagesTotal = 4, createdAt = "2026-11-17T19:59:00"),
    )

fun failedUpload() = readingUpload().copy(material = readingUpload().material!!.copy(status = "failed", error = null))

fun loadedState(
    materials: List<MaterialDto> = sampleMaterials(),
    checked: Set<Long> = setOf(11),
) = TodaysMaterialUiState(
    loading = false,
    childName = "Omar",
    subjects = sampleSubjects(),
    selectedSubjectId = 1,
    materials = materials,
    checkedMaterialIds = checked,
    chaptersText = "Chapter 4: Photosynthesis",
)
