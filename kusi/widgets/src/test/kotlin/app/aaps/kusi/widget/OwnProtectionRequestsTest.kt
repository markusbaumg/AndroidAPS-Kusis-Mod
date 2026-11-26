package app.aaps.kusi.widget

import app.aaps.core.interfaces.protection.AuthorizationResult
import app.aaps.core.interfaces.protection.PasswordCheck
import app.aaps.core.interfaces.protection.ProtectionCheck.Protection
import app.aaps.core.interfaces.protection.ProtectionResult
import app.aaps.core.interfaces.protection.ProtectionType
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.keys.IntKey
import app.aaps.core.keys.StringKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.implementation.protection.ProtectionCheckImpl
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * WidgetBolusActivity's protection prompts end with the activity: against the real 4.x ProtectionCheckImpl (one pending
 * request per kind, app-wide), a prompt it leaves open is cancelled in onDestroy and never shows up later in the main
 * activity; a prompt of someone else is never touched.
 */
class OwnProtectionRequestsTest {

    private val preferences: Preferences = mock()
    private lateinit var protectionCheck: ProtectionCheckImpl

    @BeforeEach
    fun setup() {
        // master password set, every level asks for it, no session (timeout 0 = always ask)
        whenever(preferences.get(StringKey.ProtectionMasterPassword)).thenReturn("hash")
        whenever(preferences.get(IntKey.ProtectionTimeout)).thenReturn(0)
        whenever(preferences.get(IntKey.ProtectionTypeApplication)).thenReturn(ProtectionType.MASTER_PASSWORD.ordinal)
        whenever(preferences.get(IntKey.ProtectionTypeBolus)).thenReturn(ProtectionType.MASTER_PASSWORD.ordinal)
        whenever(preferences.get(IntKey.ProtectionTypeSettings)).thenReturn(ProtectionType.MASTER_PASSWORD.ordinal)
        protectionCheck = ProtectionCheckImpl(preferences, mock<PasswordCheck>(), mock<DateUtil>())
    }

    @Test
    fun `an open application prompt is cancelled when the activity goes away`() {
        val requests = OwnProtectionRequests(protectionCheck)
        val results = mutableListOf<ProtectionResult>()
        requests.requestProtection(Protection.APPLICATION) { results += it }
        assertThat(protectionCheck.pendingRequest.value).isNotNull()

        requests.cancelPending()

        assertThat(results).containsExactly(ProtectionResult.CANCELLED)
        // nothing left for the main activity's ProtectionHost to show
        assertThat(protectionCheck.pendingRequest.value).isNull()
        assertThat(protectionCheck.pendingAuthRequest.value).isNull()
        // idempotent (onDestroy after done())
        requests.cancelPending()
        assertThat(results).hasSize(1)
    }

    @Test
    fun `an open bolus authorization after a granted application prompt is cancelled too`() {
        val requests = OwnProtectionRequests(protectionCheck)
        val auth = mutableListOf<AuthorizationResult>()
        requests.requestProtection(Protection.APPLICATION) { app ->
            if (app == ProtectionResult.GRANTED) requests.requestAuthorization(Protection.BOLUS) { auth += it }
        }
        // the user answers the application prompt
        protectionCheck.completeRequest(protectionCheck.pendingRequest.value!!.id, ProtectionResult.GRANTED)
        assertThat(protectionCheck.pendingAuthRequest.value).isNotNull()

        requests.cancelPending()

        assertThat(auth).containsExactly(AuthorizationResult(null, ProtectionResult.CANCELLED))
        assertThat(protectionCheck.pendingAuthRequest.value).isNull()
        assertThat(protectionCheck.pendingRequest.value).isNull()
    }

    @Test
    fun `an answered prompt is not touched`() {
        val requests = OwnProtectionRequests(protectionCheck)
        val results = mutableListOf<ProtectionResult>()
        requests.requestProtection(Protection.APPLICATION) { results += it }
        protectionCheck.completeRequest(protectionCheck.pendingRequest.value!!.id, ProtectionResult.DENIED)

        requests.cancelPending()

        assertThat(results).containsExactly(ProtectionResult.DENIED)
    }

    @Test
    fun `a later prompt of the main activity that replaced the widget's one stays open`() {
        val requests = OwnProtectionRequests(protectionCheck)
        val widget = mutableListOf<ProtectionResult>()
        requests.requestProtection(Protection.APPLICATION) { widget += it }
        // the main activity asks next: ProtectionCheck cancels the widget's prompt (stock single-slot behaviour)
        val main = mutableListOf<ProtectionResult>()
        protectionCheck.requestProtection(Protection.APPLICATION) { main += it }
        val mainId = protectionCheck.pendingRequest.value!!.id
        assertThat(widget).containsExactly(ProtectionResult.CANCELLED)

        requests.cancelPending()

        assertThat(main).isEmpty()
        assertThat(protectionCheck.pendingRequest.value?.id).isEqualTo(mainId)
    }

    @Test
    fun `a prompt granted at once leaves someone else's open prompt alone`() {
        // the main activity's settings prompt is open
        val main = mutableListOf<ProtectionResult>()
        protectionCheck.requestProtection(Protection.PREFERENCES) { main += it }
        val mainId = protectionCheck.pendingRequest.value!!.id
        // the widget's application level needs no prompt: granted at once, nothing of its own is pending
        whenever(preferences.get(IntKey.ProtectionTypeApplication)).thenReturn(ProtectionType.NONE.ordinal)
        val requests = OwnProtectionRequests(protectionCheck)
        val widget = mutableListOf<ProtectionResult>()
        requests.requestProtection(Protection.APPLICATION) { widget += it }
        assertThat(widget).containsExactly(ProtectionResult.GRANTED)

        requests.cancelPending()

        assertThat(main).isEmpty()
        assertThat(protectionCheck.pendingRequest.value?.id).isEqualTo(mainId)
    }
}
