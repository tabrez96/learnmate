package app.learnmate.ui.settings

import app.learnmate.data.api.BUDGET_BODY
import app.learnmate.data.api.ClassroomRequestDto
import app.learnmate.data.api.FakeLearnmateApi
import app.learnmate.data.api.SubjectDto
import app.learnmate.data.api.httpError
import app.learnmate.data.api.materialDto
import app.learnmate.data.classroom.ClassroomAuthResult
import app.learnmate.data.materials.MaterialRepository
import app.learnmate.data.materials.UploadFile
import app.learnmate.data.subjects.SubjectRepository
import app.learnmate.ui.material.S02Alert
import app.learnmate.ui.material.failed
import app.learnmate.ui.material.ready
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AddMaterialControllerTest {
    private val api = FakeLearnmateApi()
    private val list = listOf(SubjectDto(1, "Science", "flask", 2), SubjectDto(2, "Maths", "calculator", 1))
    private var created = 0
    private val closed = mutableListOf<Long?>()

    private fun TestScope.controller() =
        AddMaterialController(
            SubjectRepository(api),
            MaterialRepository(api),
            backgroundScope,
            onSubjectCreated = { created++ },
            onClosed = { closed += it },
        )

    private fun TestScope.opened(id: Long = 1) = controller().also { it.open(id, list) }

    private fun file(name: String = "a.pdf") = UploadFile(name, "application/pdf", byteArrayOf(1, 2, 3))

    private fun upload(
        c: AddMaterialController,
        subject: Long? = 1,
    ) = c.upload(listOf(file()), subject)

    @Test
    fun `open prefills the subject`() =
        runTest {
            val s = opened().state.value
            assertEquals(1L, s.subjectId)
            assertEquals("Add Science material", s.title())
            assertEquals("Add to Science", s.saveLabel())
            assertEquals("It shows up under Science when you start a session.", s.footer())
        }

    @Test
    fun `open with an unknown subject leaves it empty and save disabled`() =
        runTest {
            val c = opened(99)
            assertNull(c.state.value.subjectId)
            assertEquals("Add material", c.state.value.title())
            assertEquals("Add material", c.state.value.saveLabel())
            assertNull(c.state.value.footer())
            assertFalse(c.state.value.canSave)
            assertEquals(SaveStep.Ignored, c.save())
        }

    @Test
    fun `new subject disables save until created`() =
        runTest {
            val c = opened()
            api.subject = SubjectDto(9, "Art", "palette", 0)
            c.startNewSubject()
            assertNull(c.state.value.subjectId)
            assertFalse(c.state.value.canSave)
            assertEquals("Add a subject", c.state.value.title())
            c.setNewSubjectName("  Art ")
            c.saveNewSubject()
            runCurrent()
            assertEquals(1, api.calls.count { it == "createSubject" })
            assertEquals(9L, c.state.value.subjectId)
            assertNull(c.state.value.newSubject)
            assertTrue(c.state.value.canSave)
            assertEquals(1, created)
        }

    @Test
    fun `blank new subject name does not submit`() =
        runTest {
            val c = opened()
            c.startNewSubject()
            c.setNewSubjectName("  ")
            c.saveNewSubject()
            runCurrent()
            assertFalse("createSubject" in api.calls)
        }

    @Test
    fun `cancel new subject restores the previous subject`() =
        runTest {
            val c = opened(2)
            c.startNewSubject()
            c.cancelNewSubject()
            assertEquals(2L, c.state.value.subjectId)
            assertNull(c.state.value.newSubject)
        }

    @Test
    fun `new subject conflict shows the server message`() =
        runTest {
            val c = opened()
            api.failures["createSubject"] = httpError(409, """{"detail":"A subject with this name already exists"}""")
            c.startNewSubject()
            c.setNewSubjectName("Science")
            c.saveNewSubject()
            runCurrent()
            val form = c.state.value.newSubject!!
            assertEquals("A subject with this name already exists", form.error)
            assertFalse(form.busy)
            assertEquals(1, created) // the list is refreshed in case the subject was created already
            c.setNewSubjectName("Sci")
            assertNull(
                c.state.value.newSubject!!
                    .error,
            )
        }

    @Test
    fun `new subject network failure shows the network error`() =
        runTest {
            val c = opened()
            api.failures["createSubject"] = java.io.IOException("down")
            c.startNewSubject()
            c.setNewSubjectName("Art")
            c.saveNewSubject()
            runCurrent()
            assertEquals(
                app.learnmate.ui.firstrun.NETWORK_ERROR,
                c.state.value.newSubject!!
                    .error,
            )
        }

    @Test
    fun `subject can be switched before anything is picked`() =
        runTest {
            val c = opened()
            c.selectSubject(2)
            assertEquals(2L, c.state.value.subjectId)
            c.selectSubject(77)
            assertEquals(2L, c.state.value.subjectId)
        }

    @Test
    fun `picked files upload to the chosen subject and poll until ready`() =
        runTest {
            api.material = materialDto(11, "reading").copy(pagesRead = 1, pagesTotal = 4)
            api.materialPolls += materialDto(11, "reading").copy(pagesRead = 3, pagesTotal = 4)
            api.materialPolls += materialDto(11, "ready").copy(pagesRead = 4, pagesTotal = 4)
            val c = opened()
            upload(c)
            runCurrent()
            assertEquals(1, api.calls.count { it == "uploadMaterial" })
            assertEquals(1, c.state.value.uploads.size)
            assertEquals(
                1,
                c.state.value.uploads[0]
                    .material!!
                    .pagesRead,
            )
            advanceTimeBy(2_001)
            assertEquals(
                3,
                c.state.value.uploads[0]
                    .material!!
                    .pagesRead,
            )
            advanceTimeBy(2_000)
            assertTrue(
                c.state.value.uploads[0]
                    .ready,
            )
            assertEquals(
                1L,
                c.state.value.uploads[0]
                    .subjectId,
            )
        }

    @Test
    fun `picker result for an unknown subject is ignored`() =
        runTest {
            val c = opened()
            upload(c, 99)
            upload(c, null)
            c.upload(emptyList(), 1)
            runCurrent()
            assertFalse("uploadMaterial" in api.calls)
        }

    @Test
    fun `a dialog restored before the subjects load keeps the subject and takes uploads`() =
        runTest {
            val c = controller()
            c.open(1, emptyList())
            assertEquals(1L, c.state.value.subjectId)
            upload(c)
            runCurrent()
            assertEquals(1, api.calls.count { it == "uploadMaterial" })
            c.setSubjects(list)
            assertEquals(1L, c.state.value.subjectId)
            assertEquals(list, c.state.value.subjects)
        }

    @Test
    fun `loaded subjects without the restored one clear it, and an empty list is ignored`() =
        runTest {
            val c = controller()
            c.open(99, emptyList())
            c.setSubjects(emptyList())
            assertEquals(99L, c.state.value.subjectId)
            c.setSubjects(list)
            assertNull(c.state.value.subjectId)
            assertFalse(c.state.value.canSave)
        }

    @Test
    fun `closing stops polling the discarded rows`() =
        runTest {
            api.material = materialDto(11, "reading")
            val c = opened()
            upload(c)
            runCurrent()
            advanceTimeBy(2_001)
            val polls = api.calls.count { it == "material" }
            assertTrue(polls > 0)
            c.dismiss()
            advanceTimeBy(10_000)
            assertEquals(polls, api.calls.count { it == "material" })
        }

    @Test
    fun `picker result is ignored once the dialog is closed`() =
        runTest {
            val c = controller()
            upload(c)
            runCurrent()
            assertFalse("uploadMaterial" in api.calls)
        }

    @Test
    fun `subject can't change after an upload started`() =
        runTest {
            val c = opened()
            upload(c)
            runCurrent()
            c.selectSubject(2)
            c.startNewSubject()
            assertEquals(1L, c.state.value.subjectId)
            assertNull(c.state.value.newSubject)
        }

    @Test
    fun `unreadable file shows on its row`() =
        runTest {
            api.failures["uploadMaterial"] = httpError(415, """{"detail":"notes.txt isn't a photo, PDF or Word file"}""")
            val c = opened()
            upload(c)
            runCurrent()
            val row =
                c.state.value.uploads
                    .single()
            assertEquals("notes.txt isn't a photo, PDF or Word file", row.rejected)
            assertTrue(row.failed)
        }

    @Test
    fun `network failure on upload says to check the connection`() =
        runTest {
            api.failures["uploadMaterial"] = java.io.IOException("down")
            val c = opened()
            upload(c)
            runCurrent()
            assertEquals(
                "Couldn't upload. Check the connection and try again.",
                c.state.value.uploads
                    .single()
                    .rejected,
            )
        }

    @Test
    fun `budget reached on upload shows the budget alert and drops the row`() =
        runTest {
            api.failures["uploadMaterial"] = httpError(409, BUDGET_BODY)
            val c = opened()
            upload(c)
            runCurrent()
            assertTrue(
                c.state.value.uploads
                    .isEmpty(),
            )
            assertEquals(S02Alert.Budget("Monthly AI budget reached"), c.state.value.alert)
        }

    @Test
    fun `a material deleted while reading drops its row`() =
        runTest {
            api.material = materialDto(11, "reading")
            api.failures["material"] = httpError(404, """{"detail":"gone"}""")
            val c = opened()
            upload(c)
            runCurrent()
            advanceTimeBy(2_001)
            assertTrue(
                c.state.value.uploads
                    .isEmpty(),
            )
        }

    @Test
    fun `a dropped poll waits for the next one`() =
        runTest {
            api.material = materialDto(11, "reading")
            api.failures["material"] = java.io.IOException("down")
            val c = opened()
            upload(c)
            runCurrent()
            advanceTimeBy(2_001)
            api.failures.remove("material")
            api.materialPolls += materialDto(11, "ready")
            advanceTimeBy(2_000)
            assertTrue(
                c.state.value.uploads
                    .single()
                    .ready,
            )
        }

    @Test
    fun `save with blank link closes and reports the uploaded subject`() =
        runTest {
            api.material = materialDto(11, "ready")
            val c = opened()
            upload(c)
            runCurrent()
            assertEquals(SaveStep.Closed, c.save())
            assertEquals(listOf<Long?>(1L), closed)
            assertFalse(c.state.value.open)
        }

    @Test
    fun `save with nothing added reports no subject`() =
        runTest {
            val c = opened()
            assertEquals(SaveStep.Closed, c.save())
            assertEquals(listOf<Long?>(null), closed)
        }

    @Test
    fun `save waits while a file is being sent`() =
        runTest {
            val c = opened()
            upload(c)
            assertFalse(c.state.value.canSave)
            assertEquals(SaveStep.Ignored, c.save())
            c.dismiss()
            assertTrue(c.state.value.open)
        }

    @Test
    fun `save with a link asks for a token then adds it`() =
        runTest {
            val c = opened()
            val link = "https://classroom.google.com/c/abc"
            c.setLink(link)
            assertEquals(SaveStep.NeedsToken, c.save())
            assertTrue(c.state.value.saving)
            c.dismiss()
            assertTrue(c.state.value.open)
            c.onClassroomAuth(ClassroomAuthResult.Granted("tok-secret"), link, 1)
            assertFalse(
                c.state.value
                    .toString()
                    .contains("tok-secret"),
            )
            runCurrent()
            val body = api.bodies.filterIsInstance<ClassroomRequestDto>().single()
            assertEquals("tok-secret", body.accessToken)
            assertEquals(link, body.link)
            assertFalse(c.state.value.open)
            assertFalse(
                c.state.value
                    .toString()
                    .contains("tok-secret"),
            )
            assertEquals(listOf<Long?>(1L), closed)
        }

    @Test
    fun `a reopened dialog that gets a granted result stays busy until the request finishes`() =
        runTest {
            val c = controller()
            c.open(1, emptyList())
            val link = "https://classroom.google.com/c/abc"
            c.onClassroomAuth(ClassroomAuthResult.Granted("tok-secret"), link, 1)
            assertTrue(c.state.value.saving)
            assertFalse(c.state.value.canSave)
            assertEquals(link, c.state.value.link)
            assertEquals(SaveStep.Ignored, c.save())
            runCurrent()
            assertEquals(1, api.bodies.filterIsInstance<ClassroomRequestDto>().size)
            assertFalse(c.state.value.open)
            assertEquals(listOf<Long?>(1L), closed)
        }

    @Test
    fun `blocked sign-in shows the school warning`() =
        runTest {
            val c = opened()
            c.setLink("https://classroom.google.com/c/abc")
            c.save()
            c.onClassroomAuth(ClassroomAuthResult.Blocked, "https://classroom.google.com/c/abc", 1)
            assertTrue(c.state.value.classroomBlocked)
            assertFalse(c.state.value.saving)
            assertTrue(c.state.value.open)
            c.setLink("x")
            assertFalse(c.state.value.classroomBlocked)
        }

    @Test
    fun `classroom 403 shows the server detail`() =
        runTest {
            api.failures["addClassroomMaterial"] =
                httpError(403, """{"error":"classroom_access_denied","detail":"Google refused access."}""")
            val c = opened()
            c.setLink("l")
            c.save()
            c.onClassroomAuth(ClassroomAuthResult.Granted("t"), "l", 1)
            runCurrent()
            assertEquals("Google refused access.", c.state.value.classroomError)
            assertFalse(c.state.value.saving)
            assertTrue(c.state.value.open)
            assertTrue(closed.isEmpty())
        }

    @Test
    fun `classroom network failure shows the connection message`() =
        runTest {
            api.failures["addClassroomMaterial"] = java.io.IOException("down")
            val c = opened()
            c.setLink("l")
            c.save()
            c.onClassroomAuth(ClassroomAuthResult.Granted("t"), "l", 1)
            runCurrent()
            assertEquals("Couldn't reach the server. Check the connection and try again.", c.state.value.classroomError)
        }

    @Test
    fun `classroom budget shows the budget alert`() =
        runTest {
            api.failures["addClassroomMaterial"] = httpError(409, BUDGET_BODY)
            val c = opened()
            c.setLink("l")
            c.save()
            c.onClassroomAuth(ClassroomAuthResult.Granted("t"), "l", 1)
            runCurrent()
            assertEquals(S02Alert.Budget("Monthly AI budget reached"), c.state.value.alert)
            assertFalse(c.state.value.saving)
            assertTrue(c.state.value.open)
        }

    @Test
    fun `dismiss closes, or backs out of the new subject form first`() =
        runTest {
            val c = opened()
            c.startNewSubject()
            c.dismiss()
            assertNull(c.state.value.newSubject)
            assertTrue(c.state.value.open)
            c.dismiss()
            assertFalse(c.state.value.open)
            assertEquals(listOf<Long?>(null), closed)
        }
}
