package app.learnmate.ui.settings

import app.learnmate.data.api.ApiError
import app.learnmate.data.api.FamilyDto
import app.learnmate.data.api.FamilyRequestDto
import app.learnmate.data.family.FamilyRepository
import app.learnmate.ui.firstrun.CACHE_ERROR
import app.learnmate.ui.firstrun.NETWORK_ERROR
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

/** Holds the S09 logic; the screen only draws [state] and forwards taps. */
class SettingsController(
    private val family: FamilyRepository,
    private val scope: CoroutineScope,
    private val pollMillis: Long = 3_000,
) {
    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    private var pollJob: Job? = null

    fun load() {
        _state.update { it.copy(loading = true, loadFailed = false, error = null, errorSection = null) }
        scope.launch {
            try {
                val f = family.get()
                _state.update { it.copy(loading = false, family = f) }
            } catch (_: ApiError) {
                _state.update { it.copy(loading = false, loadFailed = true, error = NETWORK_ERROR) }
            }
        }
    }

    private fun clearMessages(s: SettingsUiState) = s.copy(notice = null, noticeSection = null, error = null, errorSection = null)

    private fun fail(
        section: SettingsSection,
        message: String,
    ) = _state.update { it.copy(busy = false, notice = null, noticeSection = null, error = message, errorSection = section) }

    fun sendTestMessage() {
        val s = _state.value
        if (s.busy || s.family?.telegramConnected != true) return
        _state.update { clearMessages(it).copy(busy = true) }
        scope.launch {
            try {
                family.sendTestMessage()
                _state.update { it.copy(busy = false, notice = TEST_SENT, noticeSection = SettingsSection.Telegram) }
            } catch (_: ApiError.Conflict) {
                val f = reloadOrKeep()
                _state.update { it.copy(family = f) }
                fail(SettingsSection.Telegram, TELEGRAM_NOT_CONNECTED)
            } catch (_: ApiError) {
                fail(SettingsSection.Telegram, NETWORK_ERROR)
            }
        }
    }

    private suspend fun reloadOrKeep(): FamilyDto? =
        try {
            family.get()
        } catch (_: ApiError) {
            _state.value.family
        }

    fun connectTelegram() {
        if (_state.value.busy) return
        _state.update { clearMessages(it) }
        scope.launch {
            try {
                val code = family.telegramCode()
                _state.update { it.copy(linkCode = code) }
                startPolling()
            } catch (_: ApiError) {
                fail(SettingsSection.Telegram, NETWORK_ERROR)
            }
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob =
            scope.launch {
                while (true) {
                    delay(pollMillis)
                    val f =
                        try {
                            family.get()
                        } catch (_: ApiError) {
                            null
                        }
                    if (f?.telegramConnected == true) {
                        // Publish only the connection: this read may predate a Mentor save that already completed.
                        _state.update {
                            it.copy(
                                family = it.family?.copy(telegramConnected = f.telegramConnected, telegramHandle = f.telegramHandle) ?: f,
                                linkCode = null,
                            )
                        }
                        break
                    }
                }
            }
    }

    fun setOutsideBooks(allowed: Boolean) {
        val s = _state.value
        val old = s.family ?: return
        if (s.busy) return
        _state.update { clearMessages(it).copy(family = old.copy(outsideBooksAllowed = allowed), busy = true) }
        scope.launch {
            try {
                val saved = family.save(FamilyRequestDto(old.childName, old.grade, outsideBooksAllowed = allowed))
                // Merge only the toggle: this response may predate a Telegram connection polling already published.
                _state.update { it.copy(family = it.family?.copy(outsideBooksAllowed = saved.outsideBooksAllowed) ?: saved, busy = false) }
            } catch (_: ApiError) {
                // Put back only the toggle: polling may have published a Telegram connection meanwhile.
                _state.update { it.copy(family = it.family?.copy(outsideBooksAllowed = old.outsideBooksAllowed)) }
                fail(SettingsSection.Mentor, NETWORK_ERROR)
            }
        }
    }

    fun openChangePassword() = _state.update { clearMessages(it).copy(dialog = SettingsDialog.ChangePassword()) }

    private fun editChange(edit: (SettingsDialog.ChangePassword) -> SettingsDialog.ChangePassword) =
        _state.update {
            val d = it.dialog as? SettingsDialog.ChangePassword
            if (d == null || it.busy) it else it.copy(dialog = edit(d).copy(error = null))
        }

    fun setCurrent(v: String) = editChange { it.copy(current = v) }

    fun setNewPassword(v: String) = editChange { it.copy(password = v) }

    fun setAgain(v: String) = editChange { it.copy(again = v) }

    fun setCode(v: String) = editChange { it.copy(code = v) }

    fun useCode(on: Boolean) = editChange { it.copy(useCode = on, current = "", code = "") }

    private fun dialogError(message: String) =
        _state.update {
            val d = it.dialog
            it.copy(
                busy = false,
                dialog =
                    when (d) {
                        is SettingsDialog.ChangePassword -> d.copy(error = message)
                        is SettingsDialog.DeleteData -> d.copy(error = message)
                        null -> null
                    },
            )
        }

    fun sendCode() {
        if (_state.value.busy) return
        scope.launch {
            try {
                family.sendFallbackCode()
                _state.update {
                    val d = it.dialog as? SettingsDialog.ChangePassword
                    it.copy(dialog = d?.copy(codeSent = true, error = null) ?: it.dialog)
                }
            } catch (_: ApiError.Conflict) {
                codeError(TELEGRAM_NOT_CONNECTED)
            } catch (_: ApiError) {
                codeError(NETWORK_ERROR)
            }
        }
    }

    /** A failed code request only speaks to the password dialog; it never touches `busy` or another dialog. */
    private fun codeError(message: String) =
        _state.update {
            val d = it.dialog as? SettingsDialog.ChangePassword
            if (d == null) it else it.copy(dialog = d.copy(error = message))
        }

    fun submitChangePassword() {
        val s = _state.value
        val d = s.dialog as? SettingsDialog.ChangePassword ?: return
        if (s.busy || !d.canSubmit()) return
        _state.update { it.copy(busy = true) }
        scope.launch {
            try {
                family.setFallbackPassword(
                    d.password,
                    currentPassword = d.current.takeUnless { d.useCode },
                    telegramCode = d.code.takeIf { d.useCode },
                )
                val f = reloadOrKeep()
                _state.update {
                    it.copy(
                        busy = false,
                        dialog = null,
                        family = f,
                        notice = FALLBACK_CHANGED,
                        noticeSection = SettingsSection.PinAndPassword,
                    )
                }
            } catch (_: IOException) {
                // The server took the new password; only the offline copy failed, and resending would be refused.
                _state.update { it.copy(dialog = null) }
                fail(SettingsSection.PinAndPassword, CACHE_ERROR)
            } catch (e: ApiError.Server) {
                dialogError(if (e.code == 403) (if (d.useCode) WRONG_CODE else WRONG_CURRENT) else NETWORK_ERROR)
            } catch (_: ApiError) {
                dialogError(NETWORK_ERROR)
            }
        }
    }

    fun openDeleteData() = _state.update { clearMessages(it).copy(dialog = SettingsDialog.DeleteData()) }

    fun setDeletePassword(v: String) =
        _state.update {
            val d = it.dialog as? SettingsDialog.DeleteData
            if (d == null || it.busy) it else it.copy(dialog = d.copy(password = v, error = null))
        }

    fun submitDelete() {
        val s = _state.value
        val d = s.dialog as? SettingsDialog.DeleteData ?: return
        if (s.busy || d.password.isEmpty()) return
        _state.update { it.copy(busy = true) }
        scope.launch {
            try {
                family.deleteAllData(d.password)
                _state.update {
                    it.copy(busy = false, dialog = null, notice = DATA_DELETED, noticeSection = SettingsSection.DeleteData)
                }
            } catch (e: ApiError.Server) {
                dialogError(if (e.code == 403) WRONG_FALLBACK else NETWORK_ERROR)
            } catch (_: ApiError) {
                dialogError(NETWORK_ERROR)
            }
        }
    }

    fun dismissDialog() = _state.update { if (it.busy) it else it.copy(dialog = null) }
}
