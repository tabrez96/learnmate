package app.learnmate.session.locked

import app.learnmate.data.api.ApiError
import app.learnmate.data.presence.PresenceRepository
import app.learnmate.data.session.OfflineEndRepository
import app.learnmate.data.session.SessionRepository
import app.learnmate.data.settings.EndAttemptStore
import app.learnmate.data.settings.EndAttempts
import app.learnmate.domain.PinPadState
import app.learnmate.domain.PinRules
import app.learnmate.domain.parseServerInstant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import kotlin.math.max
import kotlin.math.min
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

private const val OFFLINE_CHECK = "Can't reach the server, so the PIN can't be checked now. Try again in a moment."
private const val OFFLINE_RESEND = "Can't reach the server, so the PIN can't be sent now. Use the PIN you noted, or try again in a moment."

/** The S11 PIN logic. Wrong tries share S08's counts through [EndAttemptStore]. Never puts the PIN in a message. */
class UnlockController(
    private val sessionId: Long,
    private val presence: PresenceRepository,
    private val sessions: SessionRepository,
    private val offline: OfflineEndRepository,
    private val scope: CoroutineScope,
    private val onUnlocked: () -> Unit,
    private val now: () -> Instant = Instant::now,
    private val attempts: EndAttemptStore? = null,
) {
    private val _state = MutableStateFlow(UnlockUiState())
    val state: StateFlow<UnlockUiState> = _state

    /** Restores the stored and server tries. Input is ignored until it finishes. */
    fun load() {
        _state.update { it.copy(loading = true) }
        scope.launch {
            val local = padOf(attempts?.load(sessionId) ?: EndAttempts())
            // The server never sees offline tries: keep the larger count and fewer tries left, plus any unexpired lock.
            val restored =
                sessions.pinStatus(sessionId, now())?.let { server ->
                    server.copy(
                        wrongCount = max(server.wrongCount, local.wrongCount),
                        triesLeft = min(server.triesLeft, local.triesLeft),
                        lockedUntil = listOfNotNull(server.lockedUntil, local.lockedUntil).maxOrNull(),
                        fallbackAvailable = server.fallbackAvailable || local.fallbackAvailable,
                    )
                } ?: local
            _state.update { it.copy(pad = restored, loading = false) }
        }
    }

    private fun padOf(stored: EndAttempts): PinPadState {
        val rules = PinRules()
        return PinPadState(
            wrongCount = stored.pinWrong,
            triesLeft = stored.pinTriesLeft ?: rules.maxWrong,
            fallbackAvailable = stored.pinFallbackAvailable || stored.pinWrong >= rules.wrongBeforeFallback,
            lockedUntil = stored.pinLockedUntil?.takeIf { it > now() },
            rules = rules,
        )
    }

    fun type(digit: Int) {
        val s = _state.value
        if (s.busy || s.loading) return
        val pad = s.pad.typed(digit, now())
        _state.update { it.copy(pad = pad, error = null, pinSent = false) }
        if (pad.isComplete) submit(pad.digits)
    }

    fun delete() = _state.update { it.copy(pad = it.pad.deleted()) }

    private fun submit(pin: String) {
        _state.update { it.copy(busy = true) }
        scope.launch {
            try {
                presence.unlock(sessionId, pin)
                unlocked()
            } catch (e: ApiError.WrongPin) {
                _state.update { it.copy(pad = reconcileWrong(it.pad, e)) }
            } catch (e: ApiError.PinLocked) {
                _state.update { it.copy(pad = it.pad.serverLocked(e.retryAfterSeconds, e.fallbackAvailable, now())) }
            } catch (_: ApiError.Network) {
                checkOffline(pin)
            } catch (_: ApiError.Conflict) {
                // The server hasn't received the queued `locked` yet.
                checkOffline(pin)
            } catch (e: ApiError) {
                _state.update { it.copy(pad = it.pad.cleared(), error = e.message) }
            } finally {
                settle()
            }
        }
    }

    /** Counts the try locally too: the server may have seen fewer tries, and a local lockout or fewer tries left stay. */
    private fun reconcileWrong(
        pad: PinPadState,
        e: ApiError.WrongPin,
    ): PinPadState {
        val local = pad.wrong(now())
        val server = pad.serverWrong(e.triesLeft, e.fallbackAvailable)
        val fallback = local.fallbackAvailable || server.fallbackAvailable
        return if (local.isLocked(now())) {
            local.copy(fallbackAvailable = fallback)
        } else {
            server.copy(triesLeft = min(server.triesLeft, local.triesLeft), fallbackAvailable = fallback)
        }
    }

    private suspend fun checkOffline(pin: String) {
        if (!offline.hasCachedPin(sessionId)) {
            // Nothing to check against: not a wrong PIN, so the try budget stays as it was.
            _state.update { it.copy(pad = it.pad.cleared(), error = OFFLINE_CHECK) }
        } else if (offline.verifyPin(sessionId, pin)) {
            presence.queueUnlock(sessionId, pin)
            unlocked()
        } else {
            _state.update { it.copy(pad = it.pad.wrong(now())) }
        }
    }

    private fun unlocked() {
        _state.update { it.copy(pad = it.pad.cleared(), error = null) }
        onUnlocked()
    }

    /** Saves the tries, then frees the pad. Only the PIN fields are written: the fallback fields belong to S08. */
    private suspend fun settle() {
        try {
            val store = attempts
            if (store != null) {
                val pad = _state.value.pad
                withContext(NonCancellable) {
                    store.save(
                        sessionId,
                        store
                            .load(sessionId)
                            .copy(
                                pinWrong = pad.wrongCount,
                                pinTriesLeft = pad.triesLeft,
                                pinLockedUntil = pad.lockedUntil,
                                pinFallbackAvailable = pad.fallbackAvailable,
                            ),
                    )
                }
            }
        } catch (_: IOException) {
        } finally {
            _state.update { it.copy(busy = false) }
        }
    }

    fun resend() {
        val s = _state.value
        if (s.busy || !s.canResend(now())) return
        scope.launch {
            try {
                val dto = sessions.resendPin(sessionId)
                _state.update { it.copy(pinSent = true, error = null, resendBlockedUntil = parseServerInstant(dto.nextResendAt)) }
            } catch (e: ApiError.TooSoon) {
                _state.update { it.copy(resendBlockedUntil = now() + e.retryAfterSeconds.seconds.toJavaDuration(), error = e.detail) }
            } catch (_: ApiError.Network) {
                _state.update { it.copy(error = OFFLINE_RESEND) }
            } catch (e: ApiError) {
                _state.update { it.copy(error = e.message) }
            }
        }
    }
}
