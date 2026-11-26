package app.aaps.kusi.widget

import app.aaps.core.interfaces.protection.AuthorizationResult
import app.aaps.core.interfaces.protection.ProtectionCheck
import app.aaps.core.interfaces.protection.ProtectionResult

/**
 * KUSI: phone widgets. The protection prompts one [WidgetBolusActivity] asked for, so it can cancel them when it goes
 * away while they are still open.
 *
 * ProtectionCheck holds one pending request per kind, app-wide, and every activity's ProtectionHost shows it. A prompt
 * the widget activity leaves open (home, screen off: the activity is noHistory and finishes) would otherwise appear
 * later in the main activity, and its BOLUS follow-up too; no bolus could follow (prepare() checks isFinishing), but
 * the flow must end with the activity, as the insulin dialog's does.
 *
 * A request counts as this activity's own only when it is the new pending one right after the call: a request that was
 * granted at once (no prompt, open session) leaves nothing pending, and someone else's pending request is never
 * cancelled from here.
 */
class OwnProtectionRequests(private val protectionCheck: ProtectionCheck) {

    private var protectionId: Long? = null
    private var authId: Long? = null

    fun requestProtection(protection: ProtectionCheck.Protection, onResult: (ProtectionResult) -> Unit) {
        val before = protectionCheck.pendingRequest.value?.id
        protectionCheck.requestProtection(protection, onResult)
        protectionCheck.pendingRequest.value?.id?.takeIf { it != before }?.let { protectionId = it }
    }

    fun requestAuthorization(minimumLevel: ProtectionCheck.Protection, onResult: (AuthorizationResult) -> Unit) {
        val before = protectionCheck.pendingAuthRequest.value?.id
        protectionCheck.requestAuthorization(minimumLevel, onResult)
        protectionCheck.pendingAuthRequest.value?.id?.takeIf { it != before }?.let { authId = it }
    }

    /**
     * Cancels this activity's prompts that are still open (their callbacks get CANCELLED). A prompt that was answered or
     * replaced is not touched: ProtectionCheck completes only the pending request with that id.
     */
    fun cancelPending() {
        protectionId?.let {
            protectionId = null
            protectionCheck.completeRequest(it, ProtectionResult.CANCELLED)
        }
        authId?.let {
            authId = null
            protectionCheck.completeAuthRequest(it, AuthorizationResult(null, ProtectionResult.CANCELLED))
        }
    }
}
