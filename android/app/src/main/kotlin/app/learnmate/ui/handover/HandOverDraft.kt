package app.learnmate.ui.handover

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.ZonedDateTime

/**
 * What S02 hands to S03, in memory only: the clear PIN never reaches Room, DataStore or saved state.
 * Plain class, not a data class, so the PIN never prints.
 */
class HandOverDraft(
    val sessionId: Long,
    val pin: String,
    val pinMadeAt: ZonedDateTime,
    val childName: String?,
    val subjectName: String,
    /** "learn", "recap" or "test_only" */
    val type: String,
    val questionCount: Int,
    /** Second line of summary item 1, e.g. "Science notes, chapter 4: Photosynthesis". */
    val scopeLine: String,
) {
    fun withPin(
        newPin: String,
        at: ZonedDateTime,
    ) = HandOverDraft(sessionId, newPin, at, childName, subjectName, type, questionCount, scopeLine)
}

class HandOverDrafts {
    private val ref = MutableStateFlow<HandOverDraft?>(null)

    /** The current draft; a screen that is recreated while the PIN is replaced picks up the new PIN from here. */
    val flow: StateFlow<HandOverDraft?> = ref.asStateFlow()

    fun put(draft: HandOverDraft) {
        ref.value = draft
    }

    fun peek(): HandOverDraft? = ref.value

    /** Writes [updated] only while the slot still holds [expected], so a draft that was cleared stays cleared. */
    fun replaceIf(
        expected: HandOverDraft,
        updated: HandOverDraft,
    ): Boolean = ref.compareAndSet(expected, updated)

    fun clear() {
        ref.value = null
    }
}
