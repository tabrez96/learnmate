package app.learnmate.session.end

import app.learnmate.data.api.ApiError
import app.learnmate.data.db.CurrentSessionEntity
import app.learnmate.data.session.OfflineEndRepository
import app.learnmate.data.session.SessionRepository
import app.learnmate.data.settings.EndAttemptStore
import app.learnmate.data.settings.EndAttempts
import app.learnmate.domain.EndSummary
import app.learnmate.domain.PinPadState
import app.learnmate.domain.PinRules
import app.learnmate.domain.offlineSummary
import app.learnmate.domain.parseServerInstant
import app.learnmate.domain.summaryFrom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

private const val OFFLINE_RESEND = "Can't reach the server, so the PIN can't be sent now. Use the PIN you noted, or try again in a moment."

/** Holds the S08 logic: online first, and on a network failure the cached PIN or fallback hash. Never puts a PIN or password in a message. */
class EndSessionController(
    private val sessionId: Long,
    private val testMissed: Boolean,
    private val sessions: SessionRepository,
    private val offline: OfflineEndRepository,
    private val cached: suspend () -> CurrentSessionEntity?,
    private val childName: suspend () -> String?,
    private val scope: CoroutineScope,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val now: () -> Instant = Instant::now,
    private val fallbackRules: FallbackRules = FallbackRules(),
    private val attempts: EndAttemptStore? = null,
) {
    private val _state = MutableStateFlow(EndSessionUiState(testMissed = testMissed))
    val state: StateFlow<EndSessionUiState> = _state

    /** Restores the stored and server tries. Input is ignored until it finishes, so no try can slip past a lock that is still loading. */
    fun load(openFallback: Boolean = false) {
        _state.update { it.copy(loading = true) }
        scope.launch {
            val name =
                try {
                    childName() ?: ""
                } catch (_: ApiError) {
                    ""
                }
            val stored = attempts?.load(sessionId) ?: EndAttempts()
            val local = padOf(stored)
            // The server never sees offline tries: keep the larger count and fewer tries left, plus any unexpired stored lock and the fallback link.
            val restored =
                sessions.pinStatus(sessionId, now())?.let { server ->
                    server.copy(
                        wrongCount = max(server.wrongCount, local.wrongCount),
                        triesLeft = min(server.triesLeft, local.triesLeft),
                        lockedUntil = listOfNotNull(server.lockedUntil, local.lockedUntil).maxOrNull(),
                        fallbackAvailable = server.fallbackAvailable || local.fallbackAvailable,
                    )
                } ?: local
            val fallbackLock = stored.fallbackLockedUntil?.takeIf { it > now() }
            _state.update {
                it.copy(
                    childName = name,
                    pad = restored,
                    loading = false,
                    fallbackWrong = if (fallbackLock != null) 0 else stored.fallbackWrong,
                    fallbackLockedUntil = it.fallbackLockedUntil ?: fallbackLock,
                )
            }
            if (openFallback) openFallback()
        }
    }

    private fun padOf(stored: EndAttempts): PinPadState {
        val rules = PinRules()
        val lock = stored.pinLockedUntil?.takeIf { it > now() }
        return PinPadState(
            wrongCount = stored.pinWrong,
            triesLeft = stored.pinTriesLeft ?: rules.maxWrong,
            fallbackAvailable = stored.pinFallbackAvailable || stored.pinWrong >= rules.wrongBeforeFallback,
            lockedUntil = lock,
            rules = rules,
        )
    }

    /** Saves the tries, then frees the pad. A failed write is not fatal: the counts in memory still apply until S08 is left. */
    private suspend fun settle() {
        try {
            persist()
        } catch (_: IOException) {
        } finally {
            _state.update { it.copy(busy = false) }
        }
    }

    /** Written after every counted try, so leaving S08 or killing the app can't reset a lock. */
    private suspend fun persist() {
        val store = attempts ?: return
        val s = _state.value
        withContext(NonCancellable) {
            store.save(
                sessionId,
                EndAttempts(
                    s.pad.wrongCount,
                    s.pad.triesLeft,
                    s.pad.lockedUntil,
                    s.fallbackWrong,
                    s.fallbackLockedUntil,
                    s.pad.fallbackAvailable,
                ),
            )
        }
    }

    fun type(digit: Int) {
        val s = _state.value
        if (s.busy || s.loading || s.mode != EndMode.Pin) return
        val pad = s.pad.typed(digit, now())
        _state.update { it.copy(pad = pad, error = null, pinSent = false) }
        if (pad.isComplete) submitPin(pad.digits)
    }

    fun delete() = _state.update { it.copy(pad = it.pad.deleted()) }

    private fun submitPin(pin: String) {
        _state.update { it.copy(busy = true) }
        scope.launch {
            try {
                ended(summaryFrom(sessions.end(sessionId, pin).summary, now(), zone))
            } catch (e: ApiError.WrongPin) {
                _state.update { it.copy(pad = it.pad.serverWrong(e.triesLeft, e.fallbackAvailable)) }
            } catch (e: ApiError.PinLocked) {
                _state.update { it.copy(pad = it.pad.serverLocked(e.retryAfterSeconds, e.fallbackAvailable, now())) }
            } catch (_: ApiError.Network) {
                if (offline.endWithPin(
                        sessionId,
                        pin,
                    )
                ) {
                    endedOffline(forceEnded = false)
                } else {
                    _state.update { it.copy(pad = it.pad.wrong(now())) }
                }
            } catch (e: ApiError) {
                _state.update { it.copy(pad = it.pad.cleared(), error = e.message) }
            } finally {
                settle()
            }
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

    fun openFallback() {
        if (_state.value.pad.fallbackAvailable) _state.update { it.copy(mode = EndMode.Fallback, error = null, password = "") }
    }

    fun backToPad() = _state.update { it.copy(mode = EndMode.Pin, password = "", error = null) }

    fun password(value: String) = _state.update { it.copy(password = value) }

    fun forceEnd() {
        val s = _state.value
        if (s.busy || s.loading || s.password.isEmpty() || s.fallbackLocked(now())) return
        val password = s.password
        _state.update { it.copy(busy = true) }
        scope.launch {
            try {
                ended(summaryFrom(sessions.forceEnd(sessionId, password, null).summary, now(), zone))
            } catch (e: ApiError.WrongPin) {
                // One budget for online and offline tries: what the server has left is what the device continues from.
                val used = (fallbackRules.maxWrong - e.triesLeft).coerceAtLeast(0)
                _state.update { it.copy(fallbackTriesLeft = e.triesLeft, fallbackWrong = used, password = "") }
            } catch (e: ApiError.PinLocked) {
                val until = now() + e.retryAfterSeconds.seconds.toJavaDuration()
                _state.update {
                    it.copy(
                        fallbackLockedUntil = until,
                        fallbackLockFromServer = true,
                        fallbackWrong = 0,
                        fallbackTriesLeft = null,
                        password = "",
                    )
                }
            } catch (_: ApiError.Network) {
                if (offline.forceEnd(sessionId, password)) endedOffline(forceEnded = true) else localFallbackWrong()
            } catch (e: ApiError) {
                _state.update { it.copy(error = e.message) }
            } finally {
                settle()
            }
        }
    }

    private fun localFallbackWrong() =
        _state.update {
            val count = it.fallbackWrong + 1
            if (count >= fallbackRules.maxWrong) {
                it.copy(
                    fallbackWrong = 0,
                    fallbackTriesLeft = null,
                    fallbackLockedUntil = now() + fallbackRules.lockout.toJavaDuration(),
                    fallbackLockFromServer = false,
                    password = "",
                )
            } else {
                it.copy(fallbackWrong = count, fallbackTriesLeft = fallbackRules.maxWrong - count, password = "")
            }
        }

    private fun ended(summary: EndSummary) =
        _state.update { it.copy(mode = EndMode.Ended, summary = summary, password = "", pad = it.pad.cleared(), error = null) }

    /** The offline repository has already marked the cache row ended and queued the outbox event. */
    private suspend fun endedOffline(forceEnded: Boolean) {
        val session = cached() ?: return
        ended(offlineSummary(session, testMissed, forceEnded, now(), zone))
    }
}
