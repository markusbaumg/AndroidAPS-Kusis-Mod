package app.aaps.kusi.calmhome.nav

import androidx.compose.runtime.Immutable
import app.aaps.core.data.model.RM
import app.aaps.core.data.ue.Action
import app.aaps.core.interfaces.navigation.ElementType
import app.aaps.core.interfaces.protection.ProtectionCheck
import app.aaps.core.interfaces.protection.ProtectionResult

/**
 * More → "Loop and pump" (design §4.7, step 4): Pause loop 1 h, Resume, Disconnect pump for a stock duration,
 * Reconnect. Each one is **exactly a button of the stock RunningModeScreen**: the same (mode, action, minutes) triple,
 * handed to the same `RunningModeManagementViewModel.executeAction`, which prepares the change on the master
 * (`BatchExecutor.prepare(BatchAction.RunningMode(mode, minutes), Sources.LoopDialog)`) and shows the one stock master
 * OkCancel. Nothing changes before that confirm; Calm home adds no running-mode code of its own.
 *
 * Which buttons show follows the stock screen's rules on the same `allowedNextModes` (RunningModeScreen: suspend and
 * disconnect sections). The stock screen sits behind `ElementType.RUNNING_MODE.protection` (ElementNavigator), so the
 * direct buttons here ask for the same protection first ([run]).
 */
data class RunningModeCommand(val mode: RM.Mode, val action: Action, val minutes: Int)

/** What "Loop and pump" offers now, from the stock view model's state; null fields = not offered */
@Immutable
data class LoopPumpOffer(
    val currentMode: RM.Mode? = null,
    /** the stock words for the current mode (Translator.translate), as the stock screen shows them */
    val currentModeText: String = "",
    val pause1h: RunningModeCommand? = null,
    val resume: RunningModeCommand? = null,
    /** Disconnect pump…: one command per stock duration, empty = not offered */
    val disconnect: List<RunningModeCommand> = emptyList(),
    val reconnect: RunningModeCommand? = null,
    /** the stock view model is still loading: nothing offered yet */
    val loading: Boolean = false
)

object LoopPump {

    /** RunningModeScreen: "1 h" in the suspend section */
    val PAUSE_1H = RunningModeCommand(RM.Mode.SUSPENDED_BY_USER, Action.SUSPEND, 60)

    /** RunningModeScreen: "Resume" while suspended by the user */
    val RESUME = RunningModeCommand(RM.Mode.RESUME, Action.RESUME, 0)

    /** RunningModeScreen: "Reconnect" while disconnected */
    val RECONNECT = RunningModeCommand(RM.Mode.RESUME, Action.RECONNECT, 0)

    /** RunningModeScreen: the disconnect section */
    fun disconnect(minutes: Int) = RunningModeCommand(RM.Mode.DISCONNECTED_PUMP, Action.DISCONNECT, minutes)

    /** The stock disconnect durations: 15 and 30 min only where the pump allows those steps, then 1, 2, 3 h */
    fun disconnectMinutes(step15mAllowed: Boolean, step30mAllowed: Boolean): List<Int> =
        listOfNotNull(15.takeIf { step15mAllowed }, 30.takeIf { step30mAllowed }, 60, 120, 180)

    /** The stock screen's rules on the stock view model's state (RunningModeScreen suspend / disconnect sections) */
    fun offer(
        currentMode: RM.Mode,
        currentModeText: String,
        allowedNextModes: List<RM.Mode>,
        step15mAllowed: Boolean,
        step30mAllowed: Boolean,
        loading: Boolean
    ): LoopPumpOffer {
        if (loading) return LoopPumpOffer(loading = true)
        return LoopPumpOffer(
            currentMode = currentMode,
            currentModeText = currentModeText,
            // Finding (b): while a pause runs, "Pause loop 1 h" would silently replace it with a new hour; More offers
            // Resume and names the running pause's end instead (the stock Modes screen keeps every option)
            pause1h = PAUSE_1H.takeIf { RM.Mode.SUSPENDED_BY_USER in allowedNextModes && currentMode != RM.Mode.SUSPENDED_BY_USER },
            resume = RESUME.takeIf { currentMode == RM.Mode.SUSPENDED_BY_USER && RM.Mode.RESUME in allowedNextModes },
            disconnect = if (RM.Mode.DISCONNECTED_PUMP in allowedNextModes) disconnectMinutes(step15mAllowed, step30mAllowed).map(::disconnect) else emptyList(),
            reconnect = RECONNECT.takeIf { currentMode == RM.Mode.DISCONNECTED_PUMP && RM.Mode.RESUME in allowedNextModes }
        )
    }

    /** The protection the stock running-mode screen sits behind */
    val PROTECTION: ProtectionCheck.Protection = ElementType.RUNNING_MODE.protection

    /**
     * Runs [command] as the stock screen would: once [protection] is granted (ElementNavigator.guarded), or straight
     * away when none is needed, the stock view model's `executeAction(mode, action, minutes)` ([execute]). Denied or
     * cancelled: nothing.
     */
    fun run(
        command: RunningModeCommand,
        protection: ProtectionCheck.Protection,
        requestProtection: (ProtectionCheck.Protection, (ProtectionResult) -> Unit) -> Unit,
        execute: (RM.Mode, Action, Int) -> Unit
    ) {
        val go = { execute(command.mode, command.action, command.minutes) }
        if (protection == ProtectionCheck.Protection.NONE) go()
        else requestProtection(protection) { result -> if (result == ProtectionResult.GRANTED) go() }
    }
}
