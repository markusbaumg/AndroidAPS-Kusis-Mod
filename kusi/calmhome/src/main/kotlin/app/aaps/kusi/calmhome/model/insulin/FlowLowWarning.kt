package app.aaps.kusi.calmhome.model.insulin

import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.widget.WidgetLogic

/**
 * KUSI: insulin flow. Owner, 30 Nov 2026: "do not lock the insulin button when you're low. I don't want this restraint."
 * Nothing in the flow locks in a LOW, an URGENT LOW or a stale low; the Insulin sheet, Own amount and the pump confirm
 * show a red warning line instead. The rule is the Insulin menu's (Calm home 1610, `lowWarningShown`: the hero says LOW or
 * URGENT LOW, fresh or as the last reading), plus the fingerstick the calculator uses when that one is below the LOW line.
 * Display only: it never blocks, never changes an amount and never pre-fills anything.
 */
object FlowLowWarning {

    /** Which glucose the warning names */
    enum class Source { SENSOR, FINGERSTICK }

    /**
     * @param heroRange Calm home's hero range (the shown or, when stale, the last reading)
     * @param fingerstickMgdl the fingerstick the calculator uses (or the one typed on S1-F), null without one. When there
     *   is one it decides alone, as the glucose the calculator counts: a fingerstick at or above the LOW line shows no
     *   warning (only reachable when the calculator has no sensor glucose of its own, F2, or the sensor reading is old)
     */
    fun source(heroRange: GlucoseRange?, fingerstickMgdl: Double?): Source? = when {
        fingerstickMgdl != null                                              -> if (fingerstickMgdl < WidgetLogic.LOW_MGDL) Source.FINGERSTICK else null
        heroRange == GlucoseRange.LOW || heroRange == GlucoseRange.URGENT_LOW -> Source.SENSOR
        else                                                                 -> null
    }

    /** What the red line on a pump confirm says about the parked amount (build panel M2, re-check N1) */
    enum class ConfirmBody {
        /** the glucose in the prepared inputs was itself below the LOW line: "The calculator counted it" */
        COUNTED,

        /** the calculator used a glucose from before this low: "Calculated with X from before this low …" */
        BEFORE,

        /** a fixed amount, the advisor's choice or a calculator without glucose: "This amount does not count it" */
        NOT_COUNTED
    }

    /**
     * Only the glucose that went into the prepare decides: a low that came after it (the parked dose is never
     * recalculated) is BEFORE, a calculator without glucose (stale low, "No meter?") is NOT_COUNTED. Words only.
     */
    fun confirmBody(intent: FlowIntent, asAdvisor: Boolean?): ConfirmBody {
        if (intent !is FlowIntent.Wizard || asAdvisor == true) return ConfirmBody.NOT_COUNTED
        val bg = intent.bgMgdl
        return when {
            intent.glucose == GlucoseSource.NONE || bg == null -> ConfirmBody.NOT_COUNTED
            bg < WidgetLogic.LOW_MGDL                          -> ConfirmBody.COUNTED
            else                                               -> ConfirmBody.BEFORE
        }
    }
}
