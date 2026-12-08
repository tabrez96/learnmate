package app.learnmate.ui.settings

import app.learnmate.data.api.ExamDto
import app.learnmate.data.api.FamilyDto
import app.learnmate.data.api.GradeDto
import app.learnmate.data.api.MaterialDto
import app.learnmate.data.api.SubjectDto
import app.learnmate.ui.material.UploadRow
import java.time.ZoneOffset
import java.time.ZonedDateTime

internal val SAMPLE_TYPED = "correct horse"
internal val SAMPLE_NEW = "brand new one"
internal val SAMPLE_SHORT = "short"

internal fun sampleFamily(
    telegram: Boolean = true,
    fallback: Boolean = true,
) = FamilyDto(
    childName = "Omar",
    grade = 7,
    outsideBooksAllowed = true,
    inactivityWarnS = 240,
    inactivityLockS = 300,
    telegramConnected = telegram,
    fallbackSet = fallback,
    telegramHandle = if (telegram) "omars_parent" else null,
    fallbackSetAt = if (fallback) "2026-11-02T10:00:00" else null,
)

internal fun sampleState(
    family: FamilyDto? = sampleFamily(),
    dialog: SettingsDialog? = null,
) = SettingsUiState(loading = false, family = family, dialog = dialog)

internal val SAMPLE_NOW: ZonedDateTime = ZonedDateTime.of(2026, 11, 10, 12, 0, 0, 0, ZoneOffset.UTC)

internal fun sampleMaterials() =
    listOf(
        MaterialDto(
            id = 21,
            subjectId = 1,
            title = "Science notes, chapter 4: Photosynthesis",
            kind = "upload",
            status = "ready",
            fileTypes = listOf("application/pdf"),
            createdAt = "2026-11-08T09:00:00Z",
        ),
        MaterialDto(
            id = 22,
            subjectId = 1,
            title = "Worksheet: Cells and tissues",
            kind = "upload",
            status = "ready",
            fileTypes = listOf("image/jpeg"),
            createdAt = "2026-10-28T09:00:00Z",
        ),
        MaterialDto(
            id = 23,
            subjectId = 1,
            title = "Google Classroom: 7B Science",
            kind = "classroom",
            status = "ready",
            createdAt = "2026-11-02T09:00:00Z",
        ),
    )

internal fun sampleSubjectList() =
    listOf(
        SubjectDto(1, "Science", "flask", 3, averagePct = 82),
        SubjectDto(2, "Maths", "calculator", 2, averagePct = 78),
        SubjectDto(3, "History", "landmark", 1, latestGrade = GradeDto("missed", at = "2026-11-05T10:00:00Z")),
        SubjectDto(4, "English", "book-open", 1),
        SubjectDto(5, "Geography", "globe", 0),
    )

internal fun sampleSubjects(
    open: Long? = 1,
    materials: List<MaterialDto> = if (open == 1L) newestFirst(sampleMaterials()) else emptyList(),
    dialog: SubjectDialog? = null,
) = SubjectsUiState(loading = false, subjects = sampleSubjectList(), openId = open, materials = materials, dialog = dialog)

internal fun sampleExamList() =
    listOf(
        ExamDto(id = 2, subjectId = 2, subjectName = "Maths", name = "unit test", date = "2026-12-04"),
        ExamDto(id = 1, subjectId = 1, subjectName = "Science", name = "half-yearly", date = "2026-11-23"),
    )

internal fun sampleExams(
    exams: List<ExamDto> = sampleExamList(),
    dialog: ExamDialog? = null,
) = ExamsUiState(loading = false, exams = exams, dialog = dialog)

internal fun sampleAddMaterial() =
    AddMaterialUiState(
        open = true,
        subjects = sampleSubjectList(),
        subjectId = 1,
        uploads =
            listOf(
                UploadRow(
                    1,
                    1,
                    "Science chapter 5: Light.pdf",
                    "application/pdf",
                    material =
                        MaterialDto(
                            id = 31,
                            subjectId = 1,
                            title = "Science chapter 5: Light",
                            kind = "upload",
                            status = "reading",
                            pagesRead = 3,
                            pagesTotal = 8,
                            fileTypes = listOf("pdf"),
                            createdAt = "2026-11-10T09:00:00Z",
                        ),
                ),
            ),
    )
