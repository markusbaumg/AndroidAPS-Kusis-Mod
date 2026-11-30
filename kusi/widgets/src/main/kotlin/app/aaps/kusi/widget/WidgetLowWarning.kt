package app.aaps.kusi.widget

import android.content.Context
import androidx.annotation.StringRes
import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.widget.WidgetLogic.Block
import app.aaps.kusi.widget.WidgetLogic.BolusInput
import app.aaps.kusi.widgets.R

/**
 * KUSI HW07: no insulin lock in a low on the home widget, a warning instead.
 *
 * Owner, 30 Nov 2026: "do not lock the insulin button when you're low. I don't want this restraint", and for the home
 * widget, the lock widget and the watch "Ja, überall gleich": the same rule as Calm home 1610. The home widget's only
 * live insulin action is the calculator pill (it opens the stock bolus wizard, which shows the BG, counts the low as a
 * negative correction and has its own confirm). Until now every quick-bolus lock disabled the pill, LOW included
 * (owner decision 25 Oct). Now LOW does not: in a fresh LOW or URGENT LOW the pill opens the wizard as in range and
 * warns (red pill, TalkBack sentence, a toast when the wizard opens).
 *
 * The rule is the one of Calm home's safety net (InsulinRules.bolusInputLowBlind): [WidgetLogic.bolusBlock] runs on an
 * input whose glucose is raised to [WidgetLogic.LOW_MGDL], so its LOW rule never matches and it goes on to the rules
 * after it. Every other block still locks, in the same order. [WidgetLogic.bolusBlock] itself is unchanged: the
 * quick-bolus pills (compiled off in the real build) keep their LOW lock, and Calm home and the insulin flow read it.
 *
 * A stale low stays locked: stale data is [Block.STALE] (it comes before LOW), as any old reading, as in Calm home 1610
 * (there "AAPS dialogs only, old glucose"). Display and routing only; no dose, amount or limit is decided here.
 */
object WidgetLowWarning {

    /** The low the calculator pill warns about. */
    enum class Kind { LOW, URGENT_LOW }

    /** [i] with a glucose below [WidgetLogic.LOW_MGDL] raised to it; anything else unchanged (no glucose stays none). */
    fun lowBlind(i: BolusInput): BolusInput {
        val bg = i.bgMgdl
        return if (bg != null && bg < WidgetLogic.LOW_MGDL) i.copy(bgMgdl = WidgetLogic.LOW_MGDL) else i
    }

    /** The calculator pill's lock: every [WidgetLogic.bolusBlock] except its LOW block. Never [Block.LOW]. */
    fun calculatorBlock(i: BolusInput): Block? = WidgetLogic.bolusBlock(lowBlind(i))

    /**
     * A fresh LOW or URGENT LOW, else null (in range, high, no glucose, stale). LOW: below [WidgetLogic.LOW_MGDL]
     * (3,9 mmol/L). URGENT LOW: below 54 mg/dL, or a low falling with a double arrow ([LockWidgetLogic.urgent], the
     * rule of the lock widget and Calm home). [arrow] = the arrow the widget shows.
     */
    fun kind(bgMgdl: Double?, bgTimestamp: Long?, now: Long, arrow: TrendArrow?): Kind? = when {
        bgMgdl == null || bgTimestamp == null || WidgetLogic.isStale(bgTimestamp, now) -> null
        bgMgdl >= WidgetLogic.LOW_MGDL                                               -> null
        LockWidgetLogic.urgent(bgMgdl, arrow)                                        -> Kind.URGENT_LOW
        else                                                                         -> Kind.LOW
    }

    /** "Glucose is low: %1$s." / "Glucose is very low: %1$s." (Calm home 1610 wording) */
    @StringRes fun titleRes(kind: Kind): Int = when (kind) {
        Kind.LOW        -> R.string.kusi_widget_low_title
        Kind.URGENT_LOW -> R.string.kusi_widget_very_low_title
    }

    /** "Glucose is low: 3,6." in [context]'s language; [bgText] as the widget shows it */
    fun title(context: Context, kind: Kind, bgText: String): String = context.getString(titleRes(kind), bgText)

    /** The toast when the wizard opens in a low: "Glucose is low: 3,6. The calculator counts it." */
    fun toast(context: Context, kind: Kind, bgText: String): String =
        title(context, kind, bgText) + " " + context.getString(R.string.kusi_widget_low_body)

    /** TalkBack of the open calculator pill in a low: "Bolus calculator. Glucose is low: 3,6." */
    fun pillDescription(context: Context, kind: Kind, bgText: String): String =
        context.getString(R.string.kusi_widget_calc_low, context.getString(R.string.kusi_widget_carbs_description), title(context, kind, bgText))
}
