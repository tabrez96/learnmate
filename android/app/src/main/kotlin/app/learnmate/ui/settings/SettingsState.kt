package app.learnmate.ui.settings

import app.learnmate.data.api.FamilyDto
import app.learnmate.ui.firstrun.MIN_PASSWORD
import app.learnmate.ui.firstrun.passwordError
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class SettingsSection(
    val label: String,
) {
    Appearance("Appearance"),
    Telegram("Telegram"),
    PinAndPassword("PIN and password"),
    Subjects("Subjects and material"),
    ExamDates("Exam dates"),
    Mentor("Mentor"),
    DeleteData("Delete data"),
}

sealed interface SettingsDialog {
    data class ChangePassword(
        val current: String = "",
        val password: String = "",
        val again: String = "",
        val useCode: Boolean = false,
        val code: String = "",
        val codeSent: Boolean = false,
        val error: String? = null,
    ) : SettingsDialog

    data class DeleteData(
        val password: String = "",
        val error: String? = null,
    ) : SettingsDialog
}

data class SettingsUiState(
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    /** Null after loading means first-run setup is not done yet. */
    val family: FamilyDto? = null,
    val linkCode: String? = null,
    val busy: Boolean = false,
    /** Success line shown under the section that caused it. */
    val notice: String? = null,
    val noticeSection: SettingsSection? = null,
    val error: String? = null,
    val errorSection: SettingsSection? = null,
    val dialog: SettingsDialog? = null,
)

private const val FORCE_END_LINE = "Force-ends a session after 3 wrong PINs."
private val DayMonth = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)

/** [setAt] is the server's naive UTC ISO time. */
fun fallbackSetLine(
    setAt: String?,
    zone: ZoneId = ZoneId.systemDefault(),
): String {
    if (setAt == null) return FORCE_END_LINE
    val local = LocalDateTime.parse(setAt).atOffset(ZoneOffset.UTC).atZoneSameInstant(zone)
    return "$FORCE_END_LINE Set ${DayMonth.format(local)}."
}

private val SixDigits = Regex("\\d{6}")

fun SettingsDialog.ChangePassword.canSubmit(): Boolean =
    passwordError(password, again) == null &&
        again == password &&
        password.length >= MIN_PASSWORD &&
        (if (useCode) code.matches(SixDigits) else current.isNotEmpty())

fun deleteTitle(child: String?) = "Delete all of ${child ?: "your child"}'s material and results"

const val TEST_SENT = "Test message sent. It arrives in Telegram in a few seconds."
const val TELEGRAM_NOT_CONNECTED = "Telegram isn't connected any more. Connect it again in Settings."
const val CODE_SENT = "Code sent to Telegram. It works once, for 10 minutes."
const val WRONG_CURRENT = "That isn't the current fallback password."
const val WRONG_CODE = "That code is wrong or has expired. Send a new one."
const val FALLBACK_CHANGED = "Fallback password changed."
const val WRONG_FALLBACK = "That isn't the fallback password."
const val DATA_DELETED = "All material and results were deleted."
const val SETUP_FIRST = "Finish setup first: this section needs your child's details and Telegram."
