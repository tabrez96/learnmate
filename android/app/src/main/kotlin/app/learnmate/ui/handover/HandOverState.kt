package app.learnmate.ui.handover

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class SummaryItem(
    val title: String,
    val subtitle: String,
)

data class HandOverUiState(
    val loading: Boolean = true,
    /** No draft (e.g. the process was killed on S03): the route goes back to S02. */
    val missing: Boolean = false,
    val childName: String? = null,
    val subjectName: String = "",
    val scopeLine: String = "",
    val type: String = "learn",
    val questionCount: Int = 10,
    val pin: String = "",
    val pinMadeAt: ZonedDateTime? = null,
    val hidden: Boolean = false,
    val confirmOpen: Boolean = false,
    val makingPin: Boolean = false,
    val newPinMade: Boolean = false,
    val pinError: String? = null,
    /** null until the family is read; false shows the Telegram warning. A failed read keeps it null. */
    val telegramConnected: Boolean? = null,
    val starting: Boolean = false,
    val startError: String? = null,
)

const val TELEGRAM_WARNING = "Telegram couldn't be reached, so the PIN wasn't sent. Note it now."
const val NEW_PIN_TITLE = "New PIN made."
const val NEW_PIN_TEXT = "The old one no longer works. The new PIN was sent to Telegram."
const val NEW_PIN_TEXT_NOT_SENT = "The old one no longer works. Note the new one now."
const val NEW_PIN_NETWORK_ERROR = "Couldn't reach the server. If a new PIN was made, it was sent to Telegram. Try again."
const val CONFIRM_TITLE = "Make a new PIN?"
const val CONFIRM_BODY = "The current PIN will stop working. The new one is shown here and sent to Telegram."

private const val BOOKS_TEXT_END = "can choose to check a question outside the books; those answers are marked."
private const val GRADE_LINE = "The session always ends with a test. The grade goes to Telegram."
private val PinStamp = DateTimeFormatter.ofPattern("EEEE d MMMM, HH:mm", Locale.ENGLISH)

val HandOverUiState.child: String get() = childName?.takeIf { it.isNotBlank() } ?: "your child"

val HandOverUiState.childCap: String get() = child.replaceFirstChar { it.uppercase() }

val HandOverUiState.summary: List<SummaryItem>
    get() {
        val second =
            when (type) {
                "test_only" -> SummaryItem("Test only: $questionCount questions, no lesson", "The grade goes to Telegram.")
                "recap" -> SummaryItem("Recap lesson, then a $questionCount-question test", GRADE_LINE)
                else -> SummaryItem("Lesson, then a $questionCount-question test", GRADE_LINE)
            }
        return listOfNotNull(
            SummaryItem(subjectName, scopeLine),
            second,
            SummaryItem(
                "If $child leaves Learnmate or stops using it",
                "You get a Telegram alert. After 5 minutes with no activity the session locks until you enter the PIN.",
            ),
            if (type == "test_only") null else SummaryItem("Answers come from the books", "$childCap $BOOKS_TEXT_END"),
        )
    }

fun HandOverUiState.newPinText() = if (telegramConnected == false) NEW_PIN_TEXT_NOT_SENT else NEW_PIN_TEXT

fun HandOverUiState.telegramLine() = "PIN sent to your Telegram too. Keep the screen away from $child until you hand over."

fun pinChipText(at: ZonedDateTime): String = "Session PIN · " + PinStamp.format(at)
