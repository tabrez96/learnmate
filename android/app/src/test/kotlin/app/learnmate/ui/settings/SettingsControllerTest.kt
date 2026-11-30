package app.learnmate.ui.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.learnmate.data.api.DeleteDataRequestDto
import app.learnmate.data.api.FakeLearnmateApi
import app.learnmate.data.api.FallbackRequestDto
import app.learnmate.data.api.FamilyRequestDto
import app.learnmate.data.api.httpError
import app.learnmate.data.family.FamilyRepository
import app.learnmate.data.settings.FallbackPasswordCache
import app.learnmate.ui.firstrun.CACHE_ERROR
import app.learnmate.ui.firstrun.NETWORK_ERROR
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsControllerTest {
    @TempDir
    lateinit var tempDir: File

    private val job: Job = SupervisorJob()
    private val api = FakeLearnmateApi()

    private val cache by lazy {
        FallbackPasswordCache(
            PreferenceDataStoreFactory.create(
                scope = CoroutineScope(Dispatchers.IO + job),
                produceFile = { File(tempDir, "settings.preferences_pb") },
            ),
        )
    }
    private val repo by lazy { FamilyRepository(api, cache) }

    @AfterEach
    fun stop() = kotlinx.coroutines.runBlocking { job.cancelAndJoin() }

    private fun TestScope.loaded(
        telegram: Boolean = true,
        fallback: Boolean = true,
    ): SettingsController {
        api.family = sampleFamily(telegram, fallback)
        val c = SettingsController(repo, backgroundScope)
        c.load()
        runCurrent()
        return c
    }

    @Test
    fun `load shows the family`() =
        runTest {
            val c = loaded()
            assertEquals(sampleFamily(), c.state.value.family)
            assertFalse(c.state.value.loading)
        }

    @Test
    fun `load before setup leaves the family empty`() =
        runTest {
            api.failures["family"] = httpError(404, """{"detail":"No family yet"}""")
            val c = SettingsController(repo, backgroundScope)
            c.load()
            runCurrent()
            assertNull(c.state.value.family)
            assertFalse(c.state.value.loading || c.state.value.loadFailed)
        }

    @Test
    fun `load failure shows the network error`() =
        runTest {
            api.failures["family"] = IOException("down")
            val c = SettingsController(repo, backgroundScope)
            c.load()
            runCurrent()
            assertTrue(c.state.value.loadFailed)
            assertEquals(NETWORK_ERROR, c.state.value.error)
        }

    @Test
    fun `test message succeeds`() =
        runTest {
            val c = loaded()
            c.sendTestMessage()
            runCurrent()
            assertTrue("telegramTest" in api.calls)
            assertEquals(TEST_SENT, c.state.value.notice)
            assertEquals(SettingsSection.Telegram, c.state.value.noticeSection)
        }

    @Test
    fun `test message does nothing when not connected`() =
        runTest {
            val c = loaded(telegram = false)
            c.sendTestMessage()
            runCurrent()
            assertFalse("telegramTest" in api.calls)
        }

    @Test
    fun `test message conflict reloads and says Telegram is gone`() =
        runTest {
            val c = loaded()
            api.failures["telegramTest"] = httpError(409, """{"detail":"Telegram is not connected"}""")
            api.family = sampleFamily(telegram = false)
            c.sendTestMessage()
            runCurrent()
            assertEquals(TELEGRAM_NOT_CONNECTED, c.state.value.error)
            assertFalse(
                c.state.value.family!!
                    .telegramConnected,
            )
        }

    @Test
    fun `connect Telegram polls until connected`() =
        runTest {
            val c = loaded(telegram = false)
            c.connectTelegram()
            runCurrent()
            assertEquals("abc123", c.state.value.linkCode)
            advanceTimeBy(3_001)
            assertEquals("abc123", c.state.value.linkCode)
            api.family = sampleFamily(telegram = true)
            advanceTimeBy(3_000)
            assertNull(c.state.value.linkCode)
            assertTrue(
                c.state.value.family!!
                    .telegramConnected,
            )
        }

    @Test
    fun `outside books saves the choice`() =
        runTest {
            val c = loaded()
            c.setOutsideBooks(false)
            assertFalse(
                c.state.value.family!!
                    .outsideBooksAllowed,
            )
            runCurrent()
            assertEquals(FamilyRequestDto("Omar", 7, outsideBooksAllowed = false), api.bodies.single())
        }

    @Test
    fun `outside books reverts when saving fails`() =
        runTest {
            val c = loaded()
            api.failures["putFamily"] = IOException("down")
            c.setOutsideBooks(false)
            runCurrent()
            assertTrue(
                c.state.value.family!!
                    .outsideBooksAllowed,
            )
            assertEquals(NETWORK_ERROR, c.state.value.error)
            assertEquals(SettingsSection.Mentor, c.state.value.errorSection)
        }

    @Test
    fun `a failed outside books save keeps a Telegram connection published meanwhile`() =
        runTest {
            val c = loaded(telegram = false)
            c.connectTelegram()
            runCurrent()
            api.putFamilyGate = CompletableDeferred()
            api.failures["putFamily"] = IOException("down")
            c.setOutsideBooks(false)
            runCurrent()
            api.family = sampleFamily(telegram = true)
            advanceTimeBy(3_001)
            assertTrue(
                c.state.value.family!!
                    .telegramConnected,
            )
            api.putFamilyGate!!.complete(Unit)
            runCurrent()
            val f = c.state.value.family!!
            assertTrue(f.telegramConnected)
            assertTrue(f.outsideBooksAllowed)
            assertEquals(NETWORK_ERROR, c.state.value.error)
        }

    @Test
    fun `a stale outside books response keeps a Telegram connection published meanwhile`() =
        runTest {
            val c = loaded(telegram = false)
            c.connectTelegram()
            runCurrent()
            api.putFamilyGate = CompletableDeferred()
            c.setOutsideBooks(false)
            runCurrent()
            api.family = sampleFamily(telegram = true)
            advanceTimeBy(3_001)
            api.family = sampleFamily(telegram = false).copy(outsideBooksAllowed = false)
            api.putFamilyGate!!.complete(Unit)
            runCurrent()
            val f = c.state.value.family!!
            assertTrue(f.telegramConnected)
            assertFalse(f.outsideBooksAllowed)
            assertFalse(c.state.value.busy)
        }

    @Test
    fun `a stale poll keeps a Mentor choice saved meanwhile`() =
        runTest {
            val c = loaded(telegram = false)
            c.connectTelegram()
            runCurrent()
            api.family = sampleFamily(telegram = true)
            api.getFamilyGate = CompletableDeferred()
            advanceTimeBy(3_001)
            api.family = sampleFamily(telegram = true).copy(outsideBooksAllowed = false)
            c.setOutsideBooks(false)
            runCurrent()
            api.getFamilyGate!!.complete(Unit)
            runCurrent()
            val f = c.state.value.family!!
            assertTrue(f.telegramConnected)
            assertFalse(f.outsideBooksAllowed)
            assertEquals(null, c.state.value.linkCode)
        }

    @Test
    fun `a failed code request does not write into another dialog`() =
        runTest {
            val c = loaded()
            c.openChangePassword()
            api.fallbackCodeGate = CompletableDeferred()
            api.failures["fallbackCode"] = IOException("down")
            c.sendCode()
            runCurrent()
            c.dismissDialog()
            c.openDeleteData()
            api.fallbackCodeGate!!.complete(Unit)
            runCurrent()
            assertEquals(SettingsDialog.DeleteData(), c.state.value.dialog)
        }

    @Test
    fun `a failed code request leaves a pending password change busy`() =
        runTest {
            val c = loaded()
            c.fillChange(code = true)
            api.fallbackCodeGate = CompletableDeferred()
            api.putFallbackGate = CompletableDeferred()
            api.failures["fallbackCode"] = IOException("down")
            c.sendCode()
            runCurrent()
            c.submitChangePassword()
            runCurrent()
            assertTrue(c.state.value.busy)
            api.fallbackCodeGate!!.complete(Unit)
            runCurrent()
            assertTrue(c.state.value.busy)
            assertEquals(NETWORK_ERROR, (c.state.value.dialog as SettingsDialog.ChangePassword).error)
        }

    /** The fallback cache writes on a real dispatcher, so keep running the test scheduler until the dialog closes. */
    private fun TestScope.untilDialogCloses(c: SettingsController) {
        repeat(400) {
            runCurrent()
            if (c.state.value.dialog == null) return
            Thread.sleep(25)
        }
    }

    private fun SettingsController.fillChange(
        code: Boolean,
        password: String = SAMPLE_NEW,
    ) {
        openChangePassword()
        if (code) {
            useCode(true)
            setCode("123456")
        } else {
            setCurrent(SAMPLE_TYPED)
        }
        setNewPassword(password)
        setAgain(password)
    }

    @Test
    fun `change with the current password updates the cache`() =
        runTest {
            val c = loaded()
            c.fillChange(code = false)
            c.submitChangePassword()
            untilDialogCloses(c)
            assertEquals(FallbackRequestDto(SAMPLE_NEW, SAMPLE_TYPED, null), api.bodies.single())
            assertTrue(cache.verify(SAMPLE_NEW))
            assertNull(c.state.value.dialog)
            assertEquals(FALLBACK_CHANGED, c.state.value.notice)
            assertEquals(SettingsSection.PinAndPassword, c.state.value.noticeSection)
        }

    @Test
    fun `change with a code sends the code and no current password`() =
        runTest {
            val c = loaded()
            c.fillChange(code = true)
            c.submitChangePassword()
            untilDialogCloses(c)
            assertEquals(FallbackRequestDto(SAMPLE_NEW, null, "123456"), api.bodies.single())
            assertTrue(cache.verify(SAMPLE_NEW))
        }

    @Test
    fun `wrong current password and wrong code show their messages`() =
        runTest {
            val c = loaded()
            api.failures["putFallback"] = httpError(403, """{"detail":"Current password is wrong"}""")
            c.fillChange(code = false)
            c.submitChangePassword()
            runCurrent()
            assertEquals(WRONG_CURRENT, (c.state.value.dialog as SettingsDialog.ChangePassword).error)
            c.useCode(true)
            c.setCode("123456")
            c.submitChangePassword()
            runCurrent()
            assertEquals(WRONG_CODE, (c.state.value.dialog as SettingsDialog.ChangePassword).error)
            assertFalse(cache.verify(SAMPLE_NEW))
        }

    @Test
    fun `editing the dialog clears its error`() =
        runTest {
            val c = loaded()
            api.failures["putFallback"] = httpError(403, """{"detail":"x"}""")
            c.fillChange(code = false)
            c.submitChangePassword()
            runCurrent()
            c.setCurrent("other one")
            assertNull((c.state.value.dialog as SettingsDialog.ChangePassword).error)
        }

    @Test
    fun `change with a network failure keeps the dialog open`() =
        runTest {
            val c = loaded()
            api.failures["putFallback"] = IOException("down")
            c.fillChange(code = false)
            c.submitChangePassword()
            runCurrent()
            assertEquals(NETWORK_ERROR, (c.state.value.dialog as SettingsDialog.ChangePassword).error)
            assertFalse(c.state.value.busy)
        }

    @Test
    fun `an invalid form is not submitted`() =
        runTest {
            val c = loaded()
            c.fillChange(code = false, password = SAMPLE_SHORT)
            c.submitChangePassword()
            runCurrent()
            assertFalse("putFallback" in api.calls)
        }

    @Test
    fun `send code marks the dialog and conflict shows the Telegram error`() =
        runTest {
            val c = loaded()
            c.openChangePassword()
            c.useCode(true)
            c.sendCode()
            runCurrent()
            assertTrue("fallbackCode" in api.calls)
            assertTrue((c.state.value.dialog as SettingsDialog.ChangePassword).codeSent)
            api.failures["fallbackCode"] = httpError(409, """{"detail":"Telegram is not connected"}""")
            c.sendCode()
            runCurrent()
            assertEquals(TELEGRAM_NOT_CONNECTED, (c.state.value.dialog as SettingsDialog.ChangePassword).error)
        }

    @Test
    fun `delete sends the password and reports success`() =
        runTest {
            val c = loaded()
            c.openDeleteData()
            c.submitDelete()
            runCurrent()
            assertFalse("deleteData" in api.calls)
            c.setDeletePassword(SAMPLE_TYPED)
            c.submitDelete()
            runCurrent()
            assertEquals(DeleteDataRequestDto(SAMPLE_TYPED), api.bodies.single())
            assertNull(c.state.value.dialog)
            assertEquals(DATA_DELETED, c.state.value.notice)
            assertEquals(SettingsSection.DeleteData, c.state.value.noticeSection)
        }

    @Test
    fun `delete with the wrong password keeps the dialog`() =
        runTest {
            val c = loaded()
            api.failures["deleteData"] = httpError(403, """{"detail":"Wrong password"}""")
            c.openDeleteData()
            c.setDeletePassword(SAMPLE_TYPED)
            c.submitDelete()
            runCurrent()
            assertEquals(WRONG_FALLBACK, (c.state.value.dialog as SettingsDialog.DeleteData).error)
        }

    @Test
    fun `dismiss closes the dialog`() =
        runTest {
            val c = loaded()
            c.openDeleteData()
            c.dismissDialog()
            assertNull(c.state.value.dialog)
        }

    @Test
    fun `a cache failure closes the dialog and says so`() =
        runTest {
            api.family = sampleFamily()
            // The server accepts, then the cache write is what fails.
            val broken = FamilyRepository(api, FallbackPasswordCache(failingStore()))
            val d = SettingsController(broken, backgroundScope)
            d.load()
            runCurrent()
            d.fillChange(code = false)
            d.submitChangePassword()
            untilDialogCloses(d)
            assertNull(d.state.value.dialog)
            assertEquals(CACHE_ERROR, d.state.value.error)
        }

    private fun failingStore() =
        object : androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
            override val data = kotlinx.coroutines.flow.emptyFlow<androidx.datastore.preferences.core.Preferences>()

            override suspend fun updateData(
                transform: suspend (androidx.datastore.preferences.core.Preferences) -> androidx.datastore.preferences.core.Preferences,
            ): androidx.datastore.preferences.core.Preferences = throw IOException("disk full")
        }
}
