package app.learnmate.ui.material

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.learnmate.data.api.BUDGET_BODY
import app.learnmate.data.api.FakeLearnmateApi
import app.learnmate.data.api.SubjectDto
import app.learnmate.data.api.httpError
import app.learnmate.data.api.materialDto
import app.learnmate.data.db.LearnmateDatabase
import app.learnmate.data.family.FamilyRepository
import app.learnmate.data.materials.MaterialRepository
import app.learnmate.data.session.SessionRepository
import app.learnmate.data.settings.FallbackPasswordCache
import app.learnmate.data.subjects.SubjectRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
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
}
