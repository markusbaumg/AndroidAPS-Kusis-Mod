package app.aaps.core.interfaces.automation.kusi

import app.aaps.core.interfaces.automation.AutomationStateInterface
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag

/**
 * KUSI: setting an automation state fails safe.
 *
 * [AutomationStateInterface.setState] accepts only a state and a value that were defined before (with
 * `setStateValues`) and throws [IllegalArgumentException] for anything else. Two callers do not check that
 * first:
 *
 * - the AutoISF activity monitor, which sets `query_got_up` = `query_it` in every loop run while `Sleeping`
 *   is `True` and all steps of the last 30 minutes fall in the last 15 (`last15Sum == last30`: no step
 *   between 15 and 30 minutes ago, also when there was no step at all). Without a defined `query_got_up` the
 *   exception goes into the APS run, and the loop run is lost.
 * - the automation action "set state", whose rule may name a state or value that was renamed or deleted
 *   since, or that a settings import does not have. The exception leaves the rule half run and goes into the
 *   automation coroutine, whose scope has no exception handler (on Android that ends the process).
 *
 * Both now go through [setIfDefined]: an undefined state or value is logged and skipped. A defined one is
 * set exactly as before.
 */
object KusiAutomationState {

    /** Sets [name] to [value] and returns true; when that throws, logs it under [tag] and returns false. */
    fun setIfDefined(states: AutomationStateInterface, name: String, value: String, aapsLogger: AAPSLogger, tag: LTag): Boolean =
        try {
            states.setState(name, value)
            true
        } catch (e: Exception) {
            aapsLogger.warn(tag, "Automation state \"$name\" not set to \"$value\", skipped: ${e.message}")
            false
        }
}
