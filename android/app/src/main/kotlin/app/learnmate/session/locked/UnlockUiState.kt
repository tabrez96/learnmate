package app.learnmate.session.locked

import app.learnmate.domain.PinPadState
import java.time.Instant

data class UnlockUiState(
    val pad: PinPadState = PinPadState(),
    val busy: Boolean = false,
    val loading: Boolean = false,
    val pinSent: Boolean = false,
    val resendBlockedUntil: Instant? = null,
    val error: String? = null,
)

/** Same rule as S08: one resend a minute. */
fun UnlockUiState.canResend(now: Instant): Boolean = resendBlockedUntil == null || now >= resendBlockedUntil
