package app.learnmate.ui.settings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.ZoneId

class SettingsStateTest {
    @Test
    fun `fallback line shows the day and month`() {
        assertEquals(
            "Force-ends a session after 3 wrong PINs. Set 2 November.",
            fallbackSetLine("2026-11-02T10:00:00", ZoneId.of("UTC")),
        )
    }

    @Test
    fun `fallback line converts from UTC to the zone`() {
        assertEquals(
            "Force-ends a session after 3 wrong PINs. Set 3 November.",
            fallbackSetLine("2026-11-02T23:30:00", ZoneId.of("Asia/Kolkata")),
        )
    }

    @Test
    fun `fallback line without a date`() {
        assertEquals("Force-ends a session after 3 wrong PINs.", fallbackSetLine(null))
    }

    private val byCurrent =
        SettingsDialog.ChangePassword(current = SAMPLE_TYPED, password = SAMPLE_NEW, again = SAMPLE_NEW)
    private val byCode = SettingsDialog.ChangePassword(useCode = true, code = "123456", password = SAMPLE_NEW, again = SAMPLE_NEW)

    @Test
    fun `current password path`() {
        assertTrue(byCurrent.canSubmit())
        assertFalse(byCurrent.copy(current = "").canSubmit())
        assertFalse(byCurrent.copy(password = SAMPLE_SHORT, again = SAMPLE_SHORT).canSubmit())
        assertFalse(byCurrent.copy(again = SAMPLE_TYPED).canSubmit())
    }

    @Test
    fun `code path needs six digits and ignores the current password`() {
        assertTrue(byCode.canSubmit())
        assertFalse(byCode.copy(code = "12345").canSubmit())
        assertFalse(byCode.copy(code = "12345a").canSubmit())
        assertFalse(byCode.copy(again = "").canSubmit())
    }

    @Test
    fun `delete title names the child`() {
        assertEquals("Delete all of Omar's material and results", deleteTitle("Omar"))
        assertEquals("Delete all of your child's material and results", deleteTitle(null))
    }
}
