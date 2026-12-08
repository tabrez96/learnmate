package app.learnmate.ui.settings

import app.learnmate.data.api.FakeLearnmateApi
import app.learnmate.data.api.MaterialDto
import app.learnmate.data.api.SubjectDto
import app.learnmate.data.api.httpError
import app.learnmate.data.materials.MaterialRepository
import app.learnmate.data.subjects.SubjectRepository
import app.learnmate.ui.firstrun.NETWORK_ERROR
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SubjectsControllerTest {
    private val api = FakeLearnmateApi()

    private fun mat(
        id: Long,
        subject: Long,
        at: String,
    ) = MaterialDto(id = id, subjectId = subject, title = "M$id", kind = "upload", status = "ready", createdAt = at)

    private fun TestScope.loaded(): SubjectsController {
        api.subjects = listOf(SubjectDto(3, "Science", "flask", 2), SubjectDto(4, "Maths", "calculator", 1))
        api.materialsBySubject[3] = listOf(mat(1, 3, "2026-01-01T10:00:00Z"), mat(2, 3, "2026-01-03T10:00:00Z"))
        api.materialsBySubject[4] = listOf(mat(5, 4, "2026-01-02T10:00:00Z"))
        val c = SubjectsController(SubjectRepository(api), MaterialRepository(api), backgroundScope)
        c.load()
        runCurrent()
        return c
    }

    @Test
    fun `load lists subjects`() =
        runTest {
            val c = loaded()
            assertEquals(
                listOf(3L, 4L),
                c.state.value.subjects
                    .map { it.id },
            )
            assertFalse(c.state.value.loading)
        }

    @Test
    fun `load failure sets loadFailed`() =
        runTest {
            api.failures["subjects"] = IOException("down")
            val c = SubjectsController(SubjectRepository(api), MaterialRepository(api), backgroundScope)
            c.load()
            runCurrent()
            assertTrue(c.state.value.loadFailed)
            assertFalse(c.state.value.loading)
        }

    @Test
    fun `showSubject reloads subjects and opens the subject with fresh material`() =
        runTest {
            val c = loaded()
            api.subjects = listOf(SubjectDto(3, "Science", "flask", 3), SubjectDto(4, "Maths", "calculator", 1))
            api.materialsBySubject[4] = listOf(mat(5, 4, "2026-01-02T10:00:00Z"), mat(6, 4, "2026-01-04T10:00:00Z"))
            c.showSubject(4)
            assertTrue(c.state.value.materialsLoading)
            runCurrent()
            assertEquals(4L, c.state.value.openId)
            assertEquals(
                listOf(6L, 5L),
                c.state.value.materials
                    .map { it.id },
            )
            assertEquals(
                3,
                c.state.value.subjects
                    .first { it.id == 3L }
                    .materialCount,
            )
            assertFalse(c.state.value.materialsLoading)
        }

    @Test
    fun `toggle opens one at a time`() =
        runTest {
            val c = loaded()
            c.toggle(3)
            runCurrent()
            c.toggle(4)
            runCurrent()
            assertEquals(4L, c.state.value.openId)
            assertEquals(
                listOf(5L),
                c.state.value.materials
                    .map { it.id },
            )
        }

    @Test
    fun `toggle on the open subject closes it`() =
        runTest {
            val c = loaded()
            c.toggle(3)
            runCurrent()
            c.toggle(3)
            assertNull(c.state.value.openId)
            assertTrue(
                c.state.value.materials
                    .isEmpty(),
            )
        }

    @Test
    fun `materials are newest first`() =
        runTest {
            val c = loaded()
            c.toggle(3)
            runCurrent()
            assertEquals(
                listOf(2L, 1L),
                c.state.value.materials
                    .map { it.id },
            )
        }

    @Test
    fun `materials failure can be retried`() =
        runTest {
            val c = loaded()
            api.failures["materials"] = IOException("down")
            c.toggle(3)
            runCurrent()
            assertTrue(c.state.value.materialsFailed)
            api.failures.clear()
            c.retryMaterials()
            runCurrent()
            assertFalse(c.state.value.materialsFailed)
            assertEquals(2, c.state.value.materials.size)
        }

    @Test
    fun `late materials for a closed subject are ignored`() =
        runTest {
            val c = loaded()
            val gate = CompletableDeferred<Unit>()
            api.materialGates[3] = gate
            c.toggle(3)
            runCurrent()
            c.toggle(4)
            runCurrent()
            gate.complete(Unit)
            runCurrent()
            assertEquals(
                listOf(5L),
                c.state.value.materials
                    .map { it.id },
            )
        }

    @Test
    fun `add subject posts the trimmed name and appends`() =
        runTest {
            val c = loaded()
            api.subject = SubjectDto(9, "Art", "palette", 0)
            c.openAdd()
            c.setName("  Art ")
            c.submit()
            runCurrent()
            assertTrue("createSubject" in api.calls)
            assertEquals(3, c.state.value.subjects.size)
            assertNull(c.state.value.dialog)
        }

    @Test
    fun `add conflict shows the server detail in the dialog`() =
        runTest {
            val c = loaded()
            api.failures["createSubject"] = httpError(409, """{"detail":"A subject with this name already exists"}""")
            c.openAdd()
            c.setName("Science")
            c.submit()
            runCurrent()
            val d = c.state.value.dialog as SubjectDialog.Add
            assertEquals("A subject with this name already exists", d.error)
            assertEquals("Science", d.name)
            assertFalse(c.state.value.busy)
        }

    @Test
    fun `typing clears the dialog error`() =
        runTest {
            val c = loaded()
            api.failures["createSubject"] = httpError(409, """{"detail":"Taken"}""")
            c.openAdd()
            c.setName("Science")
            c.submit()
            runCurrent()
            c.setName("Sciences")
            assertNull((c.state.value.dialog as SubjectDialog.Add).error)
        }

    @Test
    fun `rename patches and replaces`() =
        runTest {
            val c = loaded()
            api.subject = SubjectDto(3, "Physics", "atom", 2)
            c.openRename(3)
            assertEquals("Science", (c.state.value.dialog as SubjectDialog.Rename).name)
            c.setName("Physics")
            c.submit()
            runCurrent()
            assertTrue("patchSubject" in api.calls)
            assertEquals(
                "Physics",
                c.state.value.subjects
                    .first { it.id == 3L }
                    .name,
            )
            assertNull(c.state.value.dialog)
        }

    @Test
    fun `rename network error shows the network error`() =
        runTest {
            val c = loaded()
            api.failures["patchSubject"] = IOException("down")
            c.openRename(3)
            c.setName("Physics")
            c.submit()
            runCurrent()
            assertEquals(NETWORK_ERROR, (c.state.value.dialog as SubjectDialog.Rename).error)
            assertEquals(
                "Science",
                c.state.value.subjects
                    .first { it.id == 3L }
                    .name,
            )
        }

    @Test
    fun `rename of a vanished subject shows the message and reloads`() =
        runTest {
            val c = loaded()
            api.failures["patchSubject"] = httpError(404, """{"detail":"Subject not found"}""")
            c.openRename(3)
            c.setName("Physics")
            c.submit()
            runCurrent()
            assertEquals("Subject not found", (c.state.value.dialog as SubjectDialog.Rename).error)
            assertEquals(2, api.calls.count { it == "subjects" })
        }

    @Test
    fun `delete subject needs confirmation`() =
        runTest {
            val c = loaded()
            c.toggle(3)
            runCurrent()
            c.openDeleteSubject(3)
            assertTrue("deleteSubject" !in api.calls)
            c.submit()
            runCurrent()
            assertTrue("deleteSubject" in api.calls)
            assertEquals(
                listOf(4L),
                c.state.value.subjects
                    .map { it.id },
            )
            assertNull(c.state.value.openId)
            assertNull(c.state.value.dialog)
        }

    @Test
    fun `delete material needs confirmation`() =
        runTest {
            val c = loaded()
            c.toggle(3)
            runCurrent()
            c.openDeleteMaterial(2)
            assertTrue("deleteMaterial" !in api.calls)
            assertEquals("M2", (c.state.value.dialog as SubjectDialog.DeleteMaterial).title)
            c.submit()
            runCurrent()
            assertTrue("deleteMaterial" in api.calls)
            assertEquals(
                listOf(1L),
                c.state.value.materials
                    .map { it.id },
            )
            assertEquals(
                1,
                c.state.value.subjects
                    .first { it.id == 3L }
                    .materialCount,
            )
        }

    @Test
    fun `delete material 404 counts as deleted and reloads`() =
        runTest {
            val c = loaded()
            c.toggle(3)
            runCurrent()
            api.failures["deleteMaterial"] = httpError(404, """{"detail":"Material not found"}""")
            api.subjects = listOf(SubjectDto(3, "Science", "flask", 1), SubjectDto(4, "Maths", "calculator", 1))
            c.openDeleteMaterial(2)
            c.submit()
            runCurrent()
            assertEquals(
                listOf(1L),
                c.state.value.materials
                    .map { it.id },
            )
            assertNull(c.state.value.dialog)
            assertFalse(c.state.value.busy)
            assertEquals(
                1,
                c.state.value.subjects
                    .first { it.id == 3L }
                    .materialCount,
            )
        }

    @Test
    fun `add conflict reloads subjects the server already saved`() =
        runTest {
            val c = loaded()
            api.failures["createSubject"] = httpError(409, """{"detail":"A subject with this name already exists"}""")
            api.subjects = api.subjects + SubjectDto(9, "Art", "palette", 0)
            c.openAdd()
            c.setName("Art")
            c.submit()
            runCurrent()
            assertEquals("A subject with this name already exists", (c.state.value.dialog as SubjectDialog.Add).error)
            assertTrue(
                c.state.value.subjects
                    .any { it.name == "Art" },
            )
        }

    @Test
    fun `submit waits while the conflict reload is pending`() =
        runTest {
            val c = loaded()
            api.failures["createSubject"] = httpError(409, """{"detail":"A subject with this name already exists"}""")
            val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
            api.listSubjectsGate = gate
            c.openAdd()
            c.setName("Science")
            c.submit()
            runCurrent()
            api.failures.remove("createSubject")
            c.setName("Art")
            c.submit()
            runCurrent()
            assertEquals(1, api.calls.count { it == "createSubject" })
            gate.complete(Unit)
            runCurrent()
            c.submit()
            runCurrent()
            assertEquals(2, api.calls.count { it == "createSubject" })
        }

    @Test
    fun `delete failure keeps the row and shows the error`() =
        runTest {
            val c = loaded()
            c.toggle(3)
            runCurrent()
            api.failures["deleteMaterial"] = IOException("down")
            c.openDeleteMaterial(2)
            c.submit()
            runCurrent()
            assertEquals(2, c.state.value.materials.size)
            assertEquals(
                NETWORK_ERROR,
                c.state.value.dialog
                    ?.error,
            )
        }

    @Test
    fun `blank name does not submit`() =
        runTest {
            val c = loaded()
            c.openAdd()
            c.setName("   ")
            c.submit()
            runCurrent()
            assertTrue("createSubject" !in api.calls)
            assertFalse(c.state.value.busy)
        }

    @Test
    fun `dismiss closes the dialog`() =
        runTest {
            val c = loaded()
            c.openAdd()
            c.dismissDialog()
            assertNull(c.state.value.dialog)
        }
}
