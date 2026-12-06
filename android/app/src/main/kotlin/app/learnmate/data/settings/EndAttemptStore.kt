package app.learnmate.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import java.io.IOException
import java.time.Instant

/** Wrong tries and lock deadlines for ending one session, as this device counted them. */
data class EndAttempts(
    val pinWrong: Int = 0,
    val pinTriesLeft: Int? = null,
    val pinLockedUntil: Instant? = null,
    val fallbackWrong: Int = 0,
    val fallbackLockedUntil: Instant? = null,
    val pinFallbackAvailable: Boolean = false,
)

/** Keeps [EndAttempts] across leaving S08 and killing the app, so a lock can't be reset by navigating away. */
class EndAttemptStore(
    private val dataStore: DataStore<Preferences>,
) {
    suspend fun load(sessionId: Long): EndAttempts {
        val prefs =
            dataStore.data
                .catch { error ->
                    if (error !is IOException) throw error
                    emit(emptyPreferences())
                }.first()
        if (prefs[SessionKey] != sessionId) return EndAttempts()
        return EndAttempts(
            pinWrong = prefs[PinWrongKey] ?: 0,
            pinTriesLeft = prefs[PinTriesKey],
            pinLockedUntil = prefs[PinLockKey]?.let(Instant::ofEpochMilli),
            fallbackWrong = prefs[FallbackWrongKey] ?: 0,
            fallbackLockedUntil = prefs[FallbackLockKey]?.let(Instant::ofEpochMilli),
            pinFallbackAvailable = prefs[PinFallbackKey] ?: false,
        )
    }

    suspend fun save(
        sessionId: Long,
        attempts: EndAttempts,
    ) {
        dataStore.edit {
            it[SessionKey] = sessionId
            it[PinWrongKey] = attempts.pinWrong
            it.setOrRemove(PinTriesKey, attempts.pinTriesLeft)
            it.setOrRemove(PinLockKey, attempts.pinLockedUntil?.toEpochMilli())
            it[FallbackWrongKey] = attempts.fallbackWrong
            it.setOrRemove(FallbackLockKey, attempts.fallbackLockedUntil?.toEpochMilli())
            it[PinFallbackKey] = attempts.pinFallbackAvailable
        }
    }

    private fun <T> androidx.datastore.preferences.core.MutablePreferences.setOrRemove(
        key: Preferences.Key<T>,
        value: T?,
    ) {
        if (value == null) remove(key) else this[key] = value
    }

    private companion object {
        val SessionKey = longPreferencesKey("end_session_id")
        val PinWrongKey = intPreferencesKey("end_pin_wrong")
        val PinTriesKey = intPreferencesKey("end_pin_tries_left")
        val PinLockKey = longPreferencesKey("end_pin_locked_until")
        val FallbackWrongKey = intPreferencesKey("end_fallback_wrong")
        val FallbackLockKey = longPreferencesKey("end_fallback_locked_until")
        val PinFallbackKey = booleanPreferencesKey("end_pin_fallback_available")
    }
}
