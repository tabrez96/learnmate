package app.learnmate.ui.handover

import app.learnmate.data.api.ApiError
import app.learnmate.data.family.FamilyRepository
import app.learnmate.data.session.SessionRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime

/** Holds the S03 logic; the screen only draws [state] and forwards taps. */
class HandOverController(
    private val drafts: HandOverDrafts,
    private val sessions: SessionRepository,
    private val family: FamilyRepository,
    private val scope: CoroutineScope,
    private val now: () -> ZonedDateTime = ZonedDateTime::now,
    initialHidden: Boolean = false,
    private val onHiddenChange: (Boolean) -> Unit = {},
) {
    private val _state = MutableStateFlow(HandOverUiState(hidden = initialHidden))
    val state: StateFlow<HandOverUiState> = _state.asStateFlow()

    fun load() {
        val d = drafts.peek()
        if (d == null) {
            _state.value = HandOverUiState(loading = false, missing = true)
            return
        }
        _state.value =
            HandOverUiState(
                loading = false,
                childName = d.childName,
                subjectName = d.subjectName,
                scopeLine = d.scopeLine,
                type = d.type,
                questionCount = d.questionCount,
                pin = d.pin,
                pinMadeAt = d.pinMadeAt,
                hidden = _state.value.hidden,
            )
        // A PIN replaced by an earlier controller (the screen was recreated meanwhile) shows up here too.
        scope.launch {
            drafts.flow.filterNotNull().collect { latest ->
                _state.update { if (it.pin == latest.pin) it else it.copy(pin = latest.pin, pinMadeAt = latest.pinMadeAt) }
            }
        }
        scope.launch {
            val connected =
                try {
                    family.get()?.telegramConnected
                } catch (_: ApiError) {
                    null
                }
            _state.update { it.copy(telegramConnected = connected) }
        }
    }

    fun toggleHidden() = setHidden(!_state.value.hidden)

    private fun setHidden(hidden: Boolean) {
        _state.update { it.copy(hidden = hidden) }
        onHiddenChange(hidden)
    }

    fun askNewPin() = _state.update { it.copy(confirmOpen = true, pinError = null) }

    fun dismissNewPin() = _state.update { it.copy(confirmOpen = false) }

    fun confirmNewPin() {
        val s = _state.value
        if (s.makingPin || s.starting) return
        val draft = drafts.peek() ?: return
        _state.update { it.copy(confirmOpen = false, makingPin = true, pinError = null, newPinMade = false) }
        scope.launch {
            try {
                // The server has already dropped the old PIN, so the hash in Room must follow even if the screen goes away.
                val dto = withContext(NonCancellable) { sessions.replacePin(draft.sessionId) }
                val at = now()
                drafts.replaceIf(draft, draft.withPin(dto.pin, at))
                setHidden(false)
                _state.update { it.copy(pin = dto.pin, pinMadeAt = at, newPinMade = true, makingPin = false) }
            } catch (_: ApiError.Network) {
                // The reply may have been lost after the server made the new PIN, so the old PIN is not promised to work.
                _state.update { it.copy(makingPin = false, pinError = NEW_PIN_NETWORK_ERROR) }
            } catch (e: ApiError) {
                _state.update {
                    it.copy(makingPin = false, pinError = e.message ?: "Couldn't make a new PIN. The current PIN still works.")
                }
            }
        }
    }

    fun start(onStarted: () -> Unit) {
        val s = _state.value
        if (s.starting || s.makingPin) return
        val draft = drafts.peek() ?: return
        _state.update { it.copy(starting = true, startError = null) }
        scope.launch {
            try {
                withContext(NonCancellable) { sessions.start(draft.sessionId) }
                finishStart(onStarted)
            } catch (e: ApiError) {
                // The server may have started the session even though the reply never arrived (or the retry says 409).
                if ((e is ApiError.Network || e is ApiError.Conflict) && isRunningOnServer(draft.sessionId)) {
                    finishStart(onStarted)
                } else if (e is ApiError.Network) {
                    _state.update {
                        it.copy(
                            starting = false,
                            startError = "Couldn't reach the server. Check the connection and try again.",
                        )
                    }
                } else {
                    _state.update { it.copy(starting = false, startError = e.message ?: "Couldn't start the session. Try again.") }
                }
            }
        }
    }

    private suspend fun isRunningOnServer(sessionId: Long): Boolean =
        try {
            val current = withContext(NonCancellable) { sessions.refresh() }
            current != null && current.id == sessionId && current.state == "running"
        } catch (_: ApiError) {
            false
        }

    private fun finishStart(onStarted: () -> Unit) {
        // The clear PIN leaves memory before the session screens open.
        drafts.clear()
        _state.update { it.copy(pin = "", starting = false) }
        onStarted()
    }

    /** Back, Change and system back: drops the draft and the PIN, except while Start is running. */
    fun leave(onLeft: () -> Unit) {
        if (_state.value.starting) return
        drafts.clear()
        onLeft()
    }

    fun discard() = drafts.clear()
}
