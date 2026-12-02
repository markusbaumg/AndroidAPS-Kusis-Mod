package app.aaps.wear.kusi.confirm

import android.content.Context
import app.aaps.kusi.confirmcore.KusiConfirmBuilder
import app.aaps.kusi.confirmcore.KusiConfirmDetails
import app.aaps.kusi.confirmcore.KusiConfirmWarning
import app.aaps.wear.R
import app.aaps.wear.kusi.KusiWatchNumbers
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * KUSI: watch confirm screen. The texts of the confirm screen's extra sections (port of the text part of the 3.4.2.6
 * kusi `ConfirmScreen`). Every estimate carries "≈"; IOB and COB now → after are plain sums and do not. Numbers stay
 * with their unit (non-breaking spaces). KUSI WA11: the numbers use [KusiWatchNumbers.separator] (a comma in German,
 * de-CH too), the same as the confirm page's own total; IF05: the insulin unit is the string's ("IE" in German).
 */
class KusiConfirmText(private val context: Context) {

    private val locale: Locale = context.resources.configuration.locales[0]
    private val symbols = KusiWatchNumbers.symbols(locale)

    /** When the quick wizard enters its carbs: "in 15 min · mit Alarm", or null when now. */
    fun carbsTiming(d: KusiConfirmDetails): String? = d.carbsDelayMin?.takeIf { it > 0 && d.carbs > 0 }?.let { min ->
        context.getString(R.string.kusi_confirm_carbs_in, min) + if (d.carbsAlarm) " · " + context.getString(R.string.kusi_confirm_carbs_alarm) else ""
    }

    /** The wizard's extended carbs: "+ 20 g verzögert" and "über 2 Std, ab in 30 min", or null. */
    fun eCarbsLines(d: KusiConfirmDetails): Pair<String, String?>? = d.eCarbs?.takeIf { it > 0 }?.let { g ->
        context.getString(R.string.kusi_confirm_ecarbs_line, g) to d.eCarbsDurationH?.let { h ->
            val offset = d.eCarbsOffsetMin ?: 0
            if (offset > 0) context.getString(R.string.kusi_confirm_ecarbs_when, h, offset) else context.getString(R.string.kusi_confirm_ecarbs_when_now, h)
        }
    }

    /** How a row's value is set: the effect's headline, plain, secondary, quiet. */
    enum class Emphasis { PRIMARY, NORMAL, SECONDARY, QUIET }

    /** One row of a card: a muted label above its value. */
    data class Row(val label: String, val value: String, val emphasis: Emphasis = Emphasis.NORMAL) {

        val quiet: Boolean get() = emphasis == Emphasis.QUIET
    }

    /**
     * The effect card. Its first row is its headline (larger): the BG change, or with carbs in the same treatment the
     * carbs covered; then IOB and the rest, smaller. The insulin's drop alone ("Insulin allein") comes last and quiet
     * when there are carbs: it is not where BG goes.
     */
    fun effectRows(d: KusiConfirmDetails): List<Row> {
        val rows = ArrayList<Row>()
        val dosing = d.insulin > 0.0
        val withCarbs = dosing && d.carbs > 0
        val bg = d.bgEffectMgdl?.let { approx(glucoseDelta(it, d.unitsMgdl)) }
        val covers = d.carbsCovered?.let { c ->
            when {
                !withCarbs                                      -> approx(context.getString(R.string.kusi_confirm_grams, grams(c)))
                // the wizard's dose already nets correction, IOB, COB, trend and %: "≈ 29 von 45 g" would invite a top-up
                d.kind == app.aaps.core.interfaces.rx.weardata.KusiConfirmInputs.KIND_WIZARD -> approx(context.getString(R.string.kusi_confirm_grams, grams(c)))
                c <= d.carbs * COVERS_OF_MAX + 0.5              -> context.getString(R.string.kusi_confirm_covers_of, grams(c), d.carbs.toString())
                // more than the carbs: "≈ 50 von 45 g" reads like an error
                else                                            -> context.getString(R.string.kusi_confirm_covers_for, grams(c), d.carbs.toString())
            }
        }
        // Not for the wizard: its page (WizardDetailPage) shows the stock "New IOB", counted from the IOB terms the wizard
        // included (bolus and/or basal) plus the dose; ours counts both always, so with basal IOB excluded or negative the
        // page would show two different "IOB after" values.
        val iob = if (d.kind == app.aaps.core.interfaces.rx.weardata.KusiConfirmInputs.KIND_WIZARD) null
        else d.iobNow?.let { now -> d.iobAfter?.let { after -> context.getString(R.string.kusi_confirm_insulin, context.getString(R.string.kusi_confirm_change, iob(now), iob(after))) } } // KUSI IF05: the unit from the strings ("IE" in German)
        val cob = d.cobNow?.let { now -> d.cobAfter?.let { after -> context.getString(R.string.kusi_confirm_change, grams(now), grams(after)) + " g" } }
        when {
            withCarbs -> {
                covers?.let { rows += Row(context.getString(R.string.kusi_confirm_row_covers), it) }
                iob?.let { rows += Row(context.getString(R.string.kusi_confirm_row_iob), it) }
                bg?.let { rows += Row(context.getString(R.string.kusi_confirm_row_bg_insulin_only), it, Emphasis.QUIET) }
            }

            dosing    -> {
                bg?.let { rows += Row(context.getString(R.string.kusi_confirm_row_bg_down), it) }
                iob?.let { rows += Row(context.getString(R.string.kusi_confirm_row_iob), it) }
                covers?.let { rows += Row(context.getString(R.string.kusi_confirm_row_covers), it) }
            }

            else      -> bg?.let {
                val up = (d.bgEffectMgdl ?: 0.0) >= 0
                val over = d.carbsDurationH?.takeIf { up && d.kind == app.aaps.core.interfaces.rx.weardata.KusiConfirmInputs.KIND_ECARBS && it > 0 }
                rows += Row(
                    when {
                        over != null -> context.getString(R.string.kusi_confirm_row_bg_up_over, over)
                        up           -> context.getString(R.string.kusi_confirm_row_bg_up)
                        else         -> context.getString(R.string.kusi_confirm_row_bg_down)
                    }, it
                )
            }
        }
        cob?.let { rows += Row(context.getString(R.string.kusi_confirm_row_cob), it) }
        // the first row is the headline, the others secondary (a quiet row stays quiet)
        return rows.mapIndexed { i, r ->
            Row(r.label, r.value, if (r.emphasis == Emphasis.QUIET) Emphasis.QUIET else if (i == 0) Emphasis.PRIMARY else Emphasis.SECONDARY)
        }
    }

    /** The parts of the estimate's source: "ISF 2,5", "IC 13" (in the user's units, number and name never apart). */
    fun sourceParts(d: KusiConfirmDetails): List<String> = listOfNotNull(
        d.isfMgdl?.takeIf { it > 0.0 }?.let { "ISF " + glucose(it, d.unitsMgdl) },
        d.ic?.takeIf { it > 0.0 }?.let { "IC " + grams(it) }
    )

    /** Where the estimate comes from: "Profil: ISF 2,5 · IC 13" (in the user's units), or null. */
    fun sourceLine(d: KusiConfirmDetails): String? =
        sourceParts(d).takeIf { it.isNotEmpty() }?.let { context.getString(R.string.kusi_confirm_source, it.joinToString(" · ")) }

    fun timingRows(d: KusiConfirmDetails): List<Row> {
        val rows = ArrayList<Row>()
        d.deliverySeconds?.let { rows += Row(context.getString(R.string.kusi_confirm_row_delivery), duration(it)) }
        d.insulinPeakMin?.let { rows += Row(context.getString(R.string.kusi_confirm_row_peak), context.getString(R.string.kusi_confirm_minutes, it)) }
        d.carbsStart?.let { rows += Row(context.getString(R.string.kusi_confirm_row_start), time(it)) }
        d.carbsDurationH?.takeIf { it > 0 }?.let { rows += Row(context.getString(R.string.kusi_confirm_row_duration), context.getString(R.string.kusi_confirm_hours, it)) }
        d.lastBolusMinAgo?.let { ago ->
            val value = d.lastBolusAmount?.let { context.getString(R.string.kusi_confirm_last_bolus_value, ago, context.getString(R.string.kusi_confirm_insulin, insulin(it))) }
                ?: context.getString(R.string.kusi_confirm_last_bolus_min, ago)
            rows += Row(context.getString(R.string.kusi_confirm_row_last_bolus), value)
        }
        return rows
    }

    /**
     * The warnings as shown: BG low and falling together are one chip ("TIEF · FÄLLT") instead of two red ones. The
     * first is the most severe (the builder sorts them). Display only.
     */
    fun shownWarnings(d: KusiConfirmDetails): List<KusiConfirmWarning> {
        val low = d.warnings.firstOrNull { it.code == KusiConfirmWarning.W_BG_LOW }
        val falling = d.warnings.firstOrNull { it.code == KusiConfirmWarning.W_BG_FALLING }
        if (low == null || falling == null) return d.warnings
        val merged = KusiConfirmWarning(KusiConfirmWarning.W_LOW_FALLING, maxOf(low.level, falling.level), low.value, falling.value)
        return d.warnings.mapNotNull { if (it === low) merged else if (it === falling) null else it }
    }

    /** "3 WARNUNGEN" above the chips, or null for fewer than two. */
    fun warningsHeader(shown: List<KusiConfirmWarning>): String? =
        if (shown.size > 1) context.getString(R.string.kusi_confirm_warnings_count, shown.size).uppercase(locale) else null

    /** The warning's word, e.g. "TIEF" (always a word, never colour alone). */
    fun warningWord(w: KusiConfirmWarning): String = context.getString(
        when (w.code) {
            KusiConfirmWarning.W_BG_LOW         -> R.string.kusi_confirm_w_low
            KusiConfirmWarning.W_LOW_FALLING    -> R.string.kusi_confirm_w_low_falling
            KusiConfirmWarning.W_BG_FALLING     -> if ((w.value ?: 0.0) <= -FALLING_FAST_MGDL) R.string.kusi_confirm_w_falling_fast else R.string.kusi_confirm_w_falling
            KusiConfirmWarning.W_BG_STALE       -> R.string.kusi_confirm_w_stale
            KusiConfirmWarning.W_NO_BG          -> R.string.kusi_confirm_w_no_bg
            KusiConfirmWarning.W_RECENT_BOLUS   -> R.string.kusi_confirm_w_recent_bolus
            KusiConfirmWarning.W_NEAR_MAX_BOLUS -> R.string.kusi_confirm_w_near_max
            KusiConfirmWarning.W_CONSTRAINT     -> R.string.kusi_confirm_w_constraint
            else                                -> R.string.kusi_confirm_w_other
        }
    )

    /**
     * The warning's detail, starting with a capital: "BZ 3,6 mmol/L", "−0,7 mmol/L in 5 min", or null. Where a detail
     * may wrap it has a normal space ("−0,7 mmol/L" / "in 5 min").
     */
    fun warningDetail(d: KusiConfirmDetails, w: KusiConfirmWarning): String? = when (w.code) {
        KusiConfirmWarning.W_BG_LOW         -> w.value?.let { lowDetail(d, it) }
        KusiConfirmWarning.W_LOW_FALLING    -> listOfNotNull(w.value?.let { lowDetail(d, it) }, w.value2?.let { fallingDetail(d, it) }).joinToString("\n").ifEmpty { null }
        KusiConfirmWarning.W_BG_FALLING     -> w.value?.let { fallingDetail(d, it) }
        KusiConfirmWarning.W_BG_STALE       -> w.value?.let { context.getString(R.string.kusi_confirm_w_stale_detail, it.roundToInt()) }
        KusiConfirmWarning.W_NO_BG          -> context.getString(R.string.kusi_confirm_w_no_bg_detail)
        KusiConfirmWarning.W_RECENT_BOLUS   -> w.value?.let { ago ->
            listOfNotNull(w.value2?.let { context.getString(R.string.kusi_confirm_insulin, insulin(it)) }, minutesAgo(ago.roundToInt())).joinToString(" · ")
        }

        KusiConfirmWarning.W_NEAR_MAX_BOLUS -> w.value?.let { context.getString(R.string.kusi_confirm_w_near_max_detail, insulin(it)) }
        KusiConfirmWarning.W_CONSTRAINT     -> listOfNotNull(
            w.value?.let { context.getString(R.string.kusi_confirm_insulin, insulin(it)) },
            w.value2?.let { context.getString(R.string.kusi_confirm_grams, it.roundToInt().toString()) }
        ).takeIf { it.isNotEmpty() }?.let { context.getString(R.string.kusi_confirm_w_constraint_detail, it.joinToString(" + ")) }

        else                                -> null
    }

    private fun lowDetail(d: KusiConfirmDetails, mgdl: Double) =
        context.getString(R.string.kusi_confirm_row_bg) + " " + glucose(mgdl, d.unitsMgdl) + unitSuffix(d.unitsMgdl)

    private fun fallingDetail(d: KusiConfirmDetails, mgdl: Double) = context.getString(R.string.kusi_confirm_per_5min, glucoseDelta(mgdl, d.unitsMgdl))

    // ------------------------------------------------------------------ formatting

    private fun fmt(pattern: String, v: Double): String = DecimalFormat(pattern, symbols).format(v)

    /** Insulin exactly as offered: at least one, at most three decimals ("0,5", "1,25", "0,025"). */
    fun insulin(v: Double): String = fmt("0.0##", v)

    private fun iob(v: Double): String = fmt("0.00", v)
    private fun grams(v: Double): String = fmt("0.#", v)
    private fun approx(s: String): String = context.getString(R.string.kusi_confirm_approx, s)

    fun glucose(mgdl: Double, unitsMgdl: Boolean): String = if (unitsMgdl) fmt("0", mgdl) else fmt("0.0", mgdl * MGDL_TO_MMOL)

    /** A signed glucose change with its unit: "−1,2 mmol/L", "+32 mg/dL". */
    fun glucoseDelta(mgdl: Double, unitsMgdl: Boolean, withUnit: Boolean = true): String {
        val magnitude = glucose(abs(mgdl), unitsMgdl)
        val zero = magnitude.all { it == '0' || it == symbols.decimalSeparator }
        val sign = if (zero) "" else if (mgdl < 0) "−" else "+"
        return sign + magnitude + if (withUnit) unitSuffix(unitsMgdl) else ""
    }

    private fun unitSuffix(unitsMgdl: Boolean) = if (unitsMgdl) " mg/dL" else " mmol/L"

    /** An estimated duration without false precision: below a minute to 5 s, above to half minutes ("≈ 2½ min"). */
    fun duration(seconds: Int): String =
        if (seconds < 58) context.getString(R.string.kusi_confirm_seconds, ((seconds / 5.0).roundToInt() * 5).coerceAtLeast(5))
        else {
            val halves = (seconds / 30.0).roundToInt().coerceAtLeast(2)
            if (halves % 2 == 0) context.getString(R.string.kusi_confirm_minutes, halves / 2) else context.getString(R.string.kusi_confirm_minutes_half, halves / 2)
        }

    private fun minutesAgo(min: Int): String = context.getString(R.string.kusi_confirm_minutes_ago, min)

    private fun time(ts: Long): String =
        SimpleDateFormat(if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a", locale).format(Date(ts))

    companion object {

        /** Same factor as the phone (Constants.MGDL_TO_MMOLL). */
        const val MGDL_TO_MMOL = 1.0 / 18.0

        /** A fall of this many mg/dL per 5 min reads "falling fast", as KusiConfirmBuilder.FALLING_FAST_MGDL. */
        const val FALLING_FAST_MGDL = 10.0

        /** Up to this share of the carbs, a covered amount is shown as "≈ x von y g". */
        private const val COVERS_OF_MAX = 1.05
    }
}
