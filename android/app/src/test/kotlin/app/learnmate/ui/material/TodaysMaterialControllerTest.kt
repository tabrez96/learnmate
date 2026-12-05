package app.learnmate.ui.material

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.learnmate.data.api.BUDGET_BODY
import app.learnmate.data.api.ClassroomRequestDto
import app.learnmate.data.api.FakeLearnmateApi
import app.learnmate.data.api.SubjectDto
import app.learnmate.data.api.httpError
import app.learnmate.data.api.materialDto
import app.learnmate.data.classroom.ClassroomAuthResult
import app.learnmate.data.db.LearnmateDatabase
import app.learnmate.data.family.FamilyRepository
import app.learnmate.data.materials.MaterialRepository
import app.learnmate.data.materials.UploadFile
import app.learnmate.data.session.SessionRepository
import app.learnmate.data.settings.FallbackPasswordCache
import app.learnmate.data.subjects.SubjectRepository
import app.learnmate.ui.handover.HandOverDrafts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class TodaysMaterialControllerTest {
    @get:Rule val tmp = TemporaryFolder()

    private val job: Job = SupervisorJob()
    private val api = FakeLearnmateApi()
    private val drafts = HandOverDrafts()
    private lateinit var db: LearnmateDatabase

    @Before
    fun setUp() {
        db =
            Room
                .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), LearnmateDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        api.subjects = sampleSubjects()
        api.materialsBySubject[1] = sampleMaterials(1)
        api.materialsBySubject[2] = listOf(materialDto(21, "ready").copy(subjectId = 2, title = "Fractions"))
    }

    @After
    fun tearDown() {
        db.close()
        job.cancel()
    }

    private fun TestScope.controller(scope: CoroutineScope = backgroundScope): TodaysMaterialController {
        val cache =
            FallbackPasswordCache(
                PreferenceDataStoreFactory.create(
                    scope = CoroutineScope(Dispatchers.IO + job),
                    produceFile = { File(tmp.root, "settings.preferences_pb") },
                ),
            )
        return TodaysMaterialController(
            SubjectRepository(api),
            MaterialRepository(api),
            SessionRepository(api, db.sessionDao()),
            FamilyRepository(api, cache),
            scope,
            drafts,
        )
    }

    private fun TestScope.loaded(): TodaysMaterialController =
        controller().also {
            it.load()
            runCurrent()
        }

    @Test
    fun `load picks the first subject and lists only its material`() =
        runTest {
            val c = loaded()
            val s = c.state.value
            assertFalse(s.loading)
            assertEquals("Sam", s.childName)
            assertEquals(1L, s.selectedSubjectId)
            assertEquals(listOf(11L, 12L, 13L), s.materials.map { it.id })
        }

    @Test
    fun `load with no subjects leaves nothing picked`() =
        runTest {
            api.subjects = emptyList()
            val c = loaded()
            assertNull(c.state.value.selectedSubjectId)
            assertTrue(
                c.state.value.materials
                    .isEmpty(),
            )
            assertFalse(api.calls.contains("materials"))
        }

    @Test
    fun `load failure can be retried and a failed family fetch keeps the screen usable`() =
        runTest {
            api.failures["subjects"] = httpError(500, "{}")
            api.failures["family"] = httpError(500, "{}")
            val c = loaded()
            assertTrue(c.state.value.loadFailed)
            assertNull(c.state.value.childName)
            api.failures.clear()
            c.retry()
            runCurrent()
            assertFalse(c.state.value.loadFailed)
            assertEquals(1L, c.state.value.selectedSubjectId)
        }

    @Test
    fun `selecting another subject clears the selection and lists that subject's material`() =
        runTest {
            val c = loaded()
            c.toggleMaterial(11)
            c.selectSubject(2)
            assertTrue(
                c.state.value.checkedMaterialIds
                    .isEmpty(),
            )
            assertTrue(
                c.state.value.materials
                    .isEmpty(),
            )
            runCurrent()
            assertEquals(
                listOf(21L),
                c.state.value.materials
                    .map { it.id },
            )
            c.selectSubject(1)
            runCurrent()
            assertTrue(
                c.state.value.checkedMaterialIds
                    .isEmpty(),
            )
        }

    @Test
    fun `stale materials reply for an earlier subject is ignored`() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            api.materialGates[1] = gate
            val c = controller()
            c.load()
            runCurrent()
            c.selectSubject(2)
            runCurrent()
            gate.complete(Unit)
            runCurrent()
            assertEquals(
                listOf(21L),
                c.state.value.materials
                    .map { it.id },
            )
            assertFalse(c.state.value.materialsLoading)
        }

    @Test
    fun `older reply for the same subject does not replace the newer list`() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            api.materialGates[1] = gate
            val c = controller()
            c.load()
            runCurrent()
            api.materialGates.remove(1)
            api.materialsBySubject[1] = listOf(materialDto(41, "ready"))
            c.load()
            runCurrent()
            assertEquals(
                listOf(41L),
                c.state.value.materials
                    .map { it.id },
            )
            api.materialsBySubject[1] = listOf(materialDto(42, "ready"))
            gate.complete(Unit)
            runCurrent()
            assertEquals(
                listOf(41L),
                c.state.value.materials
                    .map { it.id },
            )
            assertFalse(c.state.value.materialsLoading)
        }

    @Test
    fun `materials failure shows and retry reloads`() =
        runTest {
            api.failures["materials"] = httpError(500, "{}")
            val c = loaded()
            assertTrue(c.state.value.materialsFailed)
            api.failures.clear()
            c.retry()
            runCurrent()
            assertFalse(c.state.value.materialsFailed)
            assertEquals(3, c.state.value.materials.size)
        }

    @Test
    fun `reading and failed material cannot be ticked`() =
        runTest {
            api.materialsBySubject[1] =
                listOf(materialDto(31, "reading"), materialDto(32, "failed"), materialDto(33, "ready"))
            val c = loaded()
            c.toggleMaterial(31)
            c.toggleMaterial(32)
            assertTrue(
                c.state.value.checkedMaterialIds
                    .isEmpty(),
            )
            c.toggleMaterial(33)
            assertEquals(setOf(33L), c.state.value.checkedMaterialIds)
            c.toggleMaterial(33)
            assertTrue(
                c.state.value.checkedMaterialIds
                    .isEmpty(),
            )
        }

    @Test
    fun `canContinue needs a picked subject and a ticked ready material`() =
        runTest {
            val c = controller()
            assertFalse(c.state.value.canContinue)
            c.load()
            runCurrent()
            assertFalse(c.state.value.canContinue)
            c.toggleMaterial(11)
            assertTrue(c.state.value.canContinue)
            c.toggleMaterial(11)
            assertFalse(c.state.value.canContinue)
        }

    @Test
    fun `continue puts the hand over draft`() =
        runTest {
            val c = loaded()
            c.toggleMaterial(11)
            var done = 0
            c.continueSession { done++ }
            runCurrent()
            withContext(Dispatchers.Default) { withTimeout(5_000) { while (done == 0) delay(10) } }
            val d = drafts.peek()!!
            assertEquals(api.withPin.id, d.sessionId)
            assertEquals(api.withPin.pin, d.pin)
            assertEquals("Science", d.subjectName)
            assertEquals("Science notes, chapter 4: Photosynthesis", d.scopeLine)
            assertEquals("Sam", d.childName)
        }

    @Test
    fun `continue posts subject_id, type learn and ticked ids then calls onDone`() =
        runTest {
            val c = loaded()
            c.toggleMaterial(13)
            c.toggleMaterial(11)
            var done = 0
            c.continueSession { done++ }
            runCurrent()
            // The session cache is written by Room on a real thread, so wait for it in real time.
            withContext(Dispatchers.Default) { withTimeout(5_000) { while (done == 0) delay(10) } }
            val request = api.sessionRequests.single()
            assertEquals(1L, request.subjectId)
            assertEquals("learn", request.type)
            assertEquals(listOf(11L, 13L), request.materialIds)
            assertEquals(1, done)
            assertFalse(c.state.value.continuing)
        }

    @Test
    fun `leaving the screen mid-create still caches the session and skips onDone`() =
        runTest {
            val screenJob = Job()
            val c = controller(CoroutineScope(StandardTestDispatcher(testScheduler) + screenJob))
            c.load()
            runCurrent()
            c.toggleMaterial(11)
            val gate = CompletableDeferred<Unit>()
            api.createGate = gate
            var done = 0
            c.continueSession { done++ }
            runCurrent()
            screenJob.cancel()
            gate.complete(Unit)
            runCurrent()
            withContext(Dispatchers.Default) { withTimeout(5_000) { while (db.sessionDao().get() == null) delay(10) } }
            assertEquals(1, api.sessionRequests.size)
            assertEquals(0, done)
        }

    @Test
    fun `a second continue while the first is running is ignored`() =
        runTest {
            val c = loaded()
            c.toggleMaterial(11)
            c.continueSession {}
            c.continueSession {}
            runCurrent()
            // The session cache is written by Room on a real thread; wait so tearDown doesn't close the db under it.
            withContext(Dispatchers.Default) { withTimeout(5_000) { while (db.sessionDao().get() == null) delay(10) } }
            assertEquals(1, api.sessionRequests.size)
        }

    @Test
    fun `continue without a ticked material does nothing`() =
        runTest {
            val c = loaded()
            c.continueSession { error("must not be called") }
            runCurrent()
            assertTrue(api.sessionRequests.isEmpty())
        }

    @Test
    fun `budget_reached shows the server message as a warning and does not call onDone`() =
        runTest {
            api.failures["createSession"] = httpError(409, BUDGET_BODY)
            val c = loaded()
            c.toggleMaterial(11)
            var done = 0
            c.continueSession { done++ }
            runCurrent()
            assertEquals(S02Alert.Budget("Monthly AI budget reached"), c.state.value.alert)
            assertEquals(0, done)
            assertFalse(c.state.value.continuing)
            c.toggleMaterial(11)
            assertNull(c.state.value.alert)
        }

    @Test
    fun `other create error shows an error alert and does not call onDone`() =
        runTest {
            api.failures["createSession"] = httpError(409, """{"detail":"A session is already running"}""")
            val c = loaded()
            c.toggleMaterial(11)
            var done = 0
            c.continueSession { done++ }
            runCurrent()
            assertEquals(S02Alert.Failed("A session is already running"), c.state.value.alert)
            assertEquals(0, done)
        }

    @Test
    fun `save subject adds it, closes the dialog and picks it`() =
        runTest {
            api.subject = SubjectDto(9, "Art", "book", 0)
            api.materialsBySubject[9] = emptyList()
            val c = loaded()
            c.openAddSubject()
            c.setAddSubjectName("  Art ")
            c.saveSubject()
            runCurrent()
            val s = c.state.value
            assertFalse(s.addSubjectOpen)
            assertEquals("", s.addSubjectName)
            assertEquals(9L, s.selectedSubjectId)
            assertEquals(9L, s.subjects.last().id)
            assertTrue(s.materials.isEmpty())
            assertFalse(s.addingSubject)
        }

    @Test
    fun `an earlier save finishing does not close or clear a reopened dialog`() =
        runTest {
            api.subject = SubjectDto(9, "Art", "book", 0)
            val gate = CompletableDeferred<Unit>()
            api.createSubjectGate = gate
            val c = loaded()
            c.openAddSubject()
            c.setAddSubjectName("Art")
            c.saveSubject()
            runCurrent()
            c.dismissAddSubject()
            c.openAddSubject()
            c.setAddSubjectName("Music")
            gate.complete(Unit)
            runCurrent()
            val s = c.state.value
            assertTrue(s.addSubjectOpen)
            assertEquals("Music", s.addSubjectName)
            assertEquals(9L, s.subjects.last().id)
            assertEquals(1L, s.selectedSubjectId)
            assertFalse(s.addingSubject)
        }

    @Test
    fun `blank subject name shows an error and calls nothing`() =
        runTest {
            val c = loaded()
            c.openAddSubject()
            c.setAddSubjectName("   ")
            c.saveSubject()
            runCurrent()
            assertEquals("Enter a subject name", c.state.value.addSubjectError)
            assertFalse(api.calls.contains("createSubject"))
            c.setAddSubjectName("A")
            assertNull(c.state.value.addSubjectError)
        }

    @Test
    fun `duplicate subject name keeps the dialog open with the server message`() =
        runTest {
            api.failures["createSubject"] = httpError(409, """{"detail":"Subject already exists"}""")
            val c = loaded()
            c.openAddSubject()
            c.setAddSubjectName("Science")
            c.saveSubject()
            runCurrent()
            assertTrue(c.state.value.addSubjectOpen)
            assertEquals("Subject already exists", c.state.value.addSubjectError)
            assertFalse(c.state.value.addingSubject)
        }

    @Test
    fun `dismissing the dialog clears the name and chapters text is capped`() =
        runTest {
            val c = loaded()
            c.openAddSubject()
            c.setAddSubjectName("Art")
            c.dismissAddSubject()
            assertFalse(c.state.value.addSubjectOpen)
            assertEquals("", c.state.value.addSubjectName)
            c.setChapters("x".repeat(2500))
            assertEquals(2000, c.state.value.chaptersText.length)
        }

    private fun file(name: String = "a.jpg") = UploadFile(name, "image/jpeg", byteArrayOf(1, 2, 3))

    private fun upload(
        status: String,
        read: Int = 0,
        error: String? = null,
    ) = materialDto(31, status).copy(subjectId = 1, pagesRead = read, pagesTotal = 4, error = error)

    @Test
    fun `upload sends the chapters text to the picked subject`() =
        runTest {
            api.material = upload("ready")
            val c = loaded()
            c.setChapters("Chapter 4")
            c.upload(listOf(file()))
            runCurrent()
            assertEquals(listOf<String?>("Chapter 4"), api.uploadChapters)
            assertEquals(1, api.calls.count { it == "uploadMaterial" })
        }

    @Test
    fun `upload polls every two seconds until ready`() =
        runTest {
            api.material = upload("reading")
            api.materialPolls += upload("reading", 2)
            api.materialPolls += upload("ready", 4)
            val c = loaded()
            c.upload(listOf(file()))
            runCurrent()
            assertEquals(0, api.calls.count { it == "material" })
            advanceTimeBy(2_000)
            runCurrent()
            assertEquals(1, api.calls.count { it == "material" })
            assertEquals(
                2,
                c.state.value.uploads
                    .single()
                    .material!!
                    .pagesRead,
            )
            advanceTimeBy(2_000)
            runCurrent()
            assertEquals(2, api.calls.count { it == "material" })
            assertTrue(
                c.state.value.uploads
                    .single()
                    .ready,
            )
            advanceTimeBy(10_000)
            runCurrent()
            assertEquals(2, api.calls.count { it == "material" })
        }

    @Test
    fun `ready upload is listed first under the subject and ticked`() =
        runTest {
            api.material = upload("ready", 4)
            val c = loaded()
            c.upload(listOf(file()))
            runCurrent()
            val s = c.state.value
            assertEquals(31L, s.materials.first().id)
            assertTrue(31L in s.checkedMaterialIds)
            assertTrue(s.canContinue)
            assertEquals(4, s.subjects.first { it.id == 1L }.materialCount)
        }

    @Test
    fun `failed upload stops polling and keeps the server error`() =
        runTest {
            api.material = upload("reading")
            api.materialPolls += upload("failed", error = "No text was found in this material.")
            val c = loaded()
            c.upload(listOf(file()))
            advanceTimeBy(2_000)
            runCurrent()
            assertTrue(
                c.state.value.uploads
                    .single()
                    .failed,
            )
            assertEquals(
                "No text was found in this material.",
                c.state.value.uploads
                    .single()
                    .material!!
                    .error,
            )
            advanceTimeBy(10_000)
            runCurrent()
            assertEquals(1, api.calls.count { it == "material" })
        }

    @Test
    fun `polling stops when the screen's scope is cancelled`() =
        runTest {
            api.material = upload("reading")
            val screen = CoroutineScope(coroutineContext + Job())
            val c = controller(screen)
            c.load()
            runCurrent()
            c.upload(listOf(file()))
            runCurrent()
            screen.cancel()
            advanceTimeBy(10_000)
            runCurrent()
            assertEquals(0, api.calls.count { it == "material" })
        }

    @Test
    fun `a dropped poll waits for the next one and a 404 removes the row`() =
        runTest {
            api.material = upload("reading")
            val c = loaded()
            c.upload(listOf(file()))
            runCurrent()
            api.failures["material"] = httpError(500, "{}")
            advanceTimeBy(2_000)
            runCurrent()
            assertEquals(1, c.state.value.uploads.size)
            api.failures["material"] = httpError(404, """{"detail":"Not found"}""")
            advanceTimeBy(2_000)
            runCurrent()
            assertTrue(
                c.state.value.uploads
                    .isEmpty(),
            )
        }

    @Test
    fun `budget reached on upload shows the server message and drops the row`() =
        runTest {
            api.failures["uploadMaterial"] = httpError(409, BUDGET_BODY)
            val c = loaded()
            c.upload(listOf(file()))
            runCurrent()
            assertEquals(S02Alert.Budget("Monthly AI budget reached"), c.state.value.alert)
            assertTrue(
                c.state.value.uploads
                    .isEmpty(),
            )
        }

    @Test
    fun `rejected file shows the server detail and a lost connection says so`() =
        runTest {
            api.failures["uploadMaterial"] = httpError(415, """{"detail":"notes.txt isn't a photo, PDF or Word file"}""")
            val c = loaded()
            c.upload(listOf(file("notes.txt")))
            runCurrent()
            assertEquals(
                "notes.txt isn't a photo, PDF or Word file",
                c.state.value.uploads
                    .single()
                    .rejected,
            )
            api.failures["uploadMaterial"] = java.io.IOException("down")
            c.upload(listOf(file()))
            runCurrent()
            assertEquals(
                "Couldn't upload. Check the connection and try again.",
                c.state.value.uploads
                    .last()
                    .rejected,
            )
        }

    @Test
    fun `several files make one row and one request each`() =
        runTest {
            api.material = upload("ready")
            val c = loaded()
            c.upload(listOf(file("a.jpg"), file("b.jpg")))
            runCurrent()
            assertEquals(2, c.state.value.uploads.size)
            assertEquals(2, api.calls.count { it == "uploadMaterial" })
            c.upload(emptyList())
            assertEquals(2, c.state.value.uploads.size)
        }

    @Test
    fun `ready upload of another subject does not touch the current selection`() =
        runTest {
            api.material = upload("reading")
            api.materialPolls += upload("ready", 4)
            val c = loaded()
            c.upload(listOf(file()))
            runCurrent()
            c.selectSubject(2)
            advanceTimeBy(2_000)
            runCurrent()
            assertTrue(
                c.state.value.checkedMaterialIds
                    .isEmpty(),
            )
            assertEquals(
                listOf(21L),
                c.state.value.materials
                    .map { it.id },
            )
            assertEquals(
                4,
                c.state.value.subjects
                    .first { it.id == 1L }
                    .materialCount,
            )
            assertTrue(
                c.state.value.visibleUploads
                    .isEmpty(),
            )
        }

    @Test
    fun `upload that became ready on another subject is ticked when its subject is picked again`() =
        runTest {
            api.material = upload("reading")
            api.materialPolls += upload("ready", 4)
            val c = loaded()
            c.upload(listOf(file()))
            runCurrent()
            c.selectSubject(2)
            advanceTimeBy(2_000)
            runCurrent()
            c.selectSubject(1)
            runCurrent()
            assertTrue(31L in c.state.value.checkedMaterialIds)
            assertTrue(c.state.value.canContinue)
        }

    @Test
    fun `a late materials list does not drop an upload that became ready meanwhile`() =
        runTest {
            api.material = upload("ready", 4)
            val c = loaded()
            val gate = CompletableDeferred<Unit>()
            api.materialGates[1] = gate
            c.load()
            c.upload(listOf(file()))
            runCurrent()
            gate.complete(Unit)
            runCurrent()
            val s = c.state.value
            assertEquals(31L, s.materials.first().id)
            assertEquals(1, s.materials.count { it.id == 31L })
            assertTrue(31L in s.checkedMaterialIds)
        }

    @Test
    fun `files picked before the subjects load are queued with their subject and chapters`() =
        runTest {
            api.material = upload("ready")
            val c = controller()
            c.upload(listOf(file()), 2, "Chapter 9")
            c.load()
            runCurrent()
            val s = c.state.value
            assertEquals(2L, s.selectedSubjectId)
            assertEquals("Chapter 9", s.chaptersText)
            assertEquals(listOf<String?>("Chapter 9"), api.uploadChapters)
            assertEquals(1, api.calls.count { it == "uploadMaterial" })
        }

    @Test
    fun `showError shows a failed alert`() =
        runTest {
            val c = loaded()
            c.showError("No camera app found. Use Choose files instead.")
            assertEquals(S02Alert.Failed("No camera app found. Use Choose files instead."), c.state.value.alert)
        }

    private fun TestScope.mathsLoaded(): TodaysMaterialController {
        api.materialsBySubject[2] = mathsMaterials()
        val c = loaded()
        c.selectSubject(2)
        runCurrent()
        return c
    }

    private suspend fun TestScope.awaitSession(c: TodaysMaterialController) {
        var done = 0
        c.continueSession { done++ }
        runCurrent()
        withContext(Dispatchers.Default) { withTimeout(5_000) { while (done == 0) delay(10) } }
    }

    @Test
    fun `test only continue sends chapters and count`() =
        runTest {
            val c = mathsLoaded()
            c.setMode(S02Mode.TestOnly)
            c.toggleChapter(202)
            c.toggleChapter(201)
            c.setQuestionCount(15)
            awaitSession(c)
            val request = api.sessionRequests.single()
            assertEquals("test_only", request.type)
            assertEquals(2L, request.subjectId)
            assertEquals(listOf(201L, 202L), request.chapterIds)
            assertEquals(emptyList<Long>(), request.materialIds)
            assertEquals(15, request.questionCount)
        }

    @Test
    fun `test only default count is 10`() =
        runTest {
            val c = mathsLoaded()
            c.setMode(S02Mode.TestOnly)
            c.toggleChapter(201)
            awaitSession(c)
            assertEquals(10, api.sessionRequests.single().questionCount)
        }

    @Test
    fun `recap continue sends one chapter`() =
        runTest {
            val c = mathsLoaded()
            c.setMode(S02Mode.Recap)
            c.pickRecapChapter(203)
            c.pickRecapChapter(201)
            awaitSession(c)
            val request = api.sessionRequests.single()
            assertEquals("recap", request.type)
            assertEquals(listOf(201L), request.chapterIds)
            assertEquals(emptyList<Long>(), request.materialIds)
            assertEquals(5, request.questionCount)
        }

    @Test
    fun `select subject clears chapter selection`() =
        runTest {
            val c = mathsLoaded()
            c.toggleChapter(201)
            c.pickRecapChapter(202)
            assertEquals(setOf(201L), c.state.value.testChapterIds)
            assertEquals(202L, c.state.value.recapChapterId)
            c.selectSubject(1)
            runCurrent()
            assertEquals(emptySet<Long>(), c.state.value.testChapterIds)
            assertNull(c.state.value.recapChapterId)
        }

    @Test
    fun `toggle chapter ignores unknown id`() =
        runTest {
            val c = mathsLoaded()
            c.toggleChapter(999)
            c.pickRecapChapter(204)
            c.pickRecapChapter(999)
            assertEquals(emptySet<Long>(), c.state.value.testChapterIds)
            assertNull(c.state.value.recapChapterId)
        }

    @Test
    fun `set question count ignores other values`() =
        runTest {
            val c = loaded()
            c.setQuestionCount(7)
            assertEquals(10, c.state.value.questionCount)
            c.setQuestionCount(5)
            assertEquals(5, c.state.value.questionCount)
        }

    private val invalidLink =
        "This isn't a Google Classroom assignment or material link. Open the post in Classroom, copy its link and paste it here."
    private val link = "https://classroom.google.com/c/NjQ1MjE/a/NjQ1/details"

    private fun classroomMaterial(status: String) = upload(status).copy(kind = "classroom", title = "Photosynthesis worksheet")

    private fun TodaysMaterialController.addLink(
        token: String = "tok-123",
        subjectId: Long? = null,
    ) {
        setClassroomLink(link)
        assertTrue(startClassroom())
        onClassroomAuth(ClassroomAuthResult.Granted(token), link, subjectId, null)
    }

    @Test
    fun `classroom link is sent once with the token and the picked subject`() =
        runTest {
            api.material = classroomMaterial("ready")
            val c = loaded()
            c.setChapters("Chapter 4")
            c.addLink(subjectId = 1)
            runCurrent()
            assertEquals(1, api.calls.count { it == "addClassroomMaterial" })
            assertEquals(ClassroomRequestDto(link, "tok-123", null, "Chapter 4"), api.bodies.single())
        }

    @Test
    fun `accepted classroom link becomes a reading row and is ticked when ready`() =
        runTest {
            api.material = classroomMaterial("reading")
            api.materialPolls += classroomMaterial("ready")
            val c = loaded()
            c.addLink()
            runCurrent()
            val row =
                c.state.value.uploads
                    .single()
            assertTrue(row.classroom)
            assertEquals("", c.state.value.classroomLink)
            assertFalse(c.state.value.classroomBusy)
            assertFalse(c.state.value.canContinue)
            advanceTimeBy(2_000)
            runCurrent()
            assertTrue(31L in c.state.value.checkedMaterialIds)
            assertTrue(c.state.value.canContinue)
        }

    @Test
    fun `invalid classroom link shows the server's message`() =
        runTest {
            api.failures["addClassroomMaterial"] =
                httpError(422, """{"error":"classroom_link_invalid","detail":"$invalidLink"}""")
            val c = loaded()
            c.addLink()
            runCurrent()
            assertEquals(invalidLink, c.state.value.classroomError)
            assertTrue(
                c.state.value.uploads
                    .isEmpty(),
            )
            assertFalse(c.state.value.classroomBusy)
            assertFalse(
                c.state.value
                    .toString()
                    .contains("tok-123"),
            )
        }

    @Test
    fun `blocked sign-in shows the blocked state and sends nothing`() =
        runTest {
            val c = loaded()
            c.setClassroomLink(link)
            assertTrue(c.startClassroom())
            c.onClassroomAuth(ClassroomAuthResult.Blocked, link, 1, null)
            runCurrent()
            assertTrue(c.state.value.classroomBlocked)
            assertFalse(c.state.value.classroomBusy)
            assertFalse(api.calls.contains("addClassroomMaterial"))
        }

    @Test
    fun `access denied from the server shows its message, not the school warning`() =
        runTest {
            api.failures["addClassroomMaterial"] =
                httpError(403, """{"error":"classroom_access_denied","detail":"Google refused access."}""")
            val c = loaded()
            c.addLink()
            runCurrent()
            assertEquals("Google refused access.", c.state.value.classroomError)
            assertFalse(c.state.value.classroomBlocked)
            assertFalse(c.state.value.classroomBusy)
        }

    @Test
    fun `lost connection while adding a link says so`() =
        runTest {
            api.failures["addClassroomMaterial"] = java.io.IOException("down")
            val c = loaded()
            c.addLink()
            runCurrent()
            assertEquals("Couldn't reach the server. Check the connection and try again.", c.state.value.classroomError)
        }

    @Test
    fun `editing the link clears the error and blocked state`() =
        runTest {
            val c = loaded()
            c.setClassroomLink(link)
            c.startClassroom()
            c.onClassroomAuth(ClassroomAuthResult.Blocked, link, 1, null)
            c.setClassroomLink(link + "x")
            assertFalse(c.state.value.classroomBlocked)
            assertNull(c.state.value.classroomError)
            c.setClassroomLink("x".repeat(2500))
            assertEquals(2000, c.state.value.classroomLink.length)
        }

    @Test
    fun `changing the subject clears the classroom error but keeps the link`() =
        runTest {
            val c = loaded()
            c.setClassroomLink(link)
            c.startClassroom()
            c.onClassroomAuth(ClassroomAuthResult.Blocked, link, 1, null)
            c.selectSubject(2)
            assertFalse(c.state.value.classroomBlocked)
            assertEquals(link, c.state.value.classroomLink)
        }

    @Test
    fun `startClassroom ignores a blank link and a second tap while busy`() =
        runTest {
            val c = loaded()
            assertFalse(c.startClassroom())
            c.setClassroomLink("   ")
            assertFalse(c.startClassroom())
            c.setClassroomLink(link)
            assertTrue(c.startClassroom())
            assertTrue(c.state.value.classroomBusy)
            assertFalse(c.startClassroom())
        }

    @Test
    fun `budget reached while adding a link shows the budget alert`() =
        runTest {
            api.failures["addClassroomMaterial"] = httpError(409, BUDGET_BODY)
            val c = loaded()
            c.addLink()
            runCurrent()
            assertEquals(S02Alert.Budget("Monthly AI budget reached"), c.state.value.alert)
            assertFalse(c.state.value.classroomBusy)
        }

    @Test
    fun `token is not kept in state`() =
        runTest {
            api.material = classroomMaterial("ready")
            val c = loaded()
            c.addLink()
            runCurrent()
            assertFalse(
                c.state.value
                    .toString()
                    .contains("tok-123"),
            )
        }

    @Test
    fun `link added before subjects load is sent after load`() =
        runTest {
            api.material = classroomMaterial("ready").copy(subjectId = 2)
            val c = controller()
            c.onClassroomAuth(ClassroomAuthResult.Granted("tok-123"), link, 2, null)
            runCurrent()
            assertFalse(api.calls.contains("addClassroomMaterial"))
            c.load()
            runCurrent()
            assertEquals(1, api.calls.count { it == "addClassroomMaterial" })
            assertEquals(2L, c.state.value.selectedSubjectId)
            assertEquals(
                2L,
                c.state.value.uploads
                    .single()
                    .subjectId,
            )
        }
}
