package app.learnmate.data.classroom

import android.content.Intent
import androidx.activity.result.IntentSenderRequest

/** Read-only scopes the server needs to open a Classroom post and download its Drive files. */
val CLASSROOM_SCOPES =
    listOf(
        "https://www.googleapis.com/auth/classroom.courses.readonly",
        "https://www.googleapis.com/auth/classroom.coursework.me.readonly",
        "https://www.googleapis.com/auth/classroom.courseworkmaterials.readonly",
        "https://www.googleapis.com/auth/drive.readonly",
    )

sealed interface ClassroomAuthResult {
    /** Not a data class: the token must never show up in toString or logs. */
    class Granted(
        val accessToken: String,
    ) : ClassroomAuthResult {
        override fun toString() = "Granted(accessToken=hidden)"
    }

    /** Google needs to show its consent screen first; launch [request] and pass the result to fromConsent. */
    class NeedsConsent(
        val request: IntentSenderRequest,
    ) : ClassroomAuthResult

    /** Google or the school refused, or the consent screen was closed without granting. */
    data object Blocked : ClassroomAuthResult
}

interface ClassroomAuthorizer {
    suspend fun authorize(): ClassroomAuthResult

    fun fromConsent(
        resultCode: Int,
        data: Intent?,
    ): ClassroomAuthResult
}
