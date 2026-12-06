package app.learnmate.session.end

import app.learnmate.domain.EndSummary
import app.learnmate.domain.PinPadState
import app.learnmate.domain.countdown
import java.time.Duration.between
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

enum class EndMode { Pin, Fallback, Ended }

/** Mirrors the server: 3 wrong fallback passwords lock force-end for an hour. */
data class FallbackRules(
    val maxWrong: Int = 3,
    val lockout: Duration = 60.minutes,
)

data class EndSessionUiState(
    val mode: EndMode = EndMode.Pin,
    val childName: String = "",
    val testMissed: Boolean = false,
    val pad: PinPadState = PinPadState(),
    val busy: Boolean = false,
    /** True from `load()` until the stored and server tries are restored. */
    val loading: Boolean = false,
    val pinSent: Boolean = false,
    val resendBlockedUntil: Instant? = null,
    val password: String = "",
    /** Local count, used only offline. */
    val fallbackWrong: Int = 0,
    /** From the server; null = not known. */
    val fallbackTriesLeft: Int? = null,
    val fallbackLockedUntil: Instant? = null,
    /** True when the server issued the lock (and told Telegram); false for a lock set on this device. */
    val fallbackLockFromServer: Boolean = false,
    val error: String? = null,
    val summary: EndSummary? = null,
)

fun EndSessionUiState.canResend(now: Instant): Boolean = resendBlockedUntil == null || now >= resendBlockedUntil

fun EndSessionUiState.fallbackLocked(now: Instant): Boolean = fallbackLockedUntil != null && now < fallbackLockedUntil

fun EndSessionUiState.fallbackNotice(now: Instant): String? {
    if (fallbackLockedUntil != null && fallbackLocked(now)) {
        val remaining = between(now, fallbackLockedUntil).toMillis().milliseconds
        val telegram = if (fallbackLockFromServer) " We told you on Telegram." else ""
        return "Too many wrong passwords. The fallback password is locked for ${countdown(remaining)}.$telegram"
    }
    val n = fallbackTriesLeft ?: return null
    return "That's not the fallback password. $n ${if (n == 1) "try" else "tries"} left before it locks for 1 hour."
}
