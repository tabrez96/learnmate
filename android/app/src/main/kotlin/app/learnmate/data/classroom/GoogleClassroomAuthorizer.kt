package app.learnmate.data.classroom

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.IntentSenderRequest
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Thin wrapper over the Play services Authorization API; the result is never logged. */
class GoogleClassroomAuthorizer(
    context: Context,
) : ClassroomAuthorizer {
    private val client = Identity.getAuthorizationClient(context)
    private val request =
        AuthorizationRequest.builder().setRequestedScopes(CLASSROOM_SCOPES.map { Scope(it) }).build()

    override suspend fun authorize(): ClassroomAuthResult =
        suspendCancellableCoroutine { cont ->
            client
                .authorize(request)
                .addOnSuccessListener { cont.resume(it.toAuthResult()) }
                .addOnFailureListener { cont.resume(ClassroomAuthResult.Blocked) }
        }

    // A school admin block shows Google's own "Access blocked" screen; closing it gives a non-OK code.
    override fun fromConsent(
        resultCode: Int,
        data: Intent?,
    ): ClassroomAuthResult {
        if (resultCode != Activity.RESULT_OK) return ClassroomAuthResult.Blocked
        return try {
            client.getAuthorizationResultFromIntent(data).toAuthResult()
        } catch (_: ApiException) {
            ClassroomAuthResult.Blocked
        }
    }

    private fun AuthorizationResult.toAuthResult(): ClassroomAuthResult {
        val pending = pendingIntent
        if (hasResolution() && pending != null) {
            return ClassroomAuthResult.NeedsConsent(IntentSenderRequest.Builder(pending.intentSender).build())
        }
        return accessToken?.let { ClassroomAuthResult.Granted(it) } ?: ClassroomAuthResult.Blocked
    }
}
