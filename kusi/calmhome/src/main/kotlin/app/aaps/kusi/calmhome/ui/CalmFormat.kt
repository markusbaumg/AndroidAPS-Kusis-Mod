package app.aaps.kusi.calmhome.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import app.aaps.core.data.configuration.Constants
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.DeviceLife
import app.aaps.kusi.widget.WidgetLogic
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Number and time formatting of Calm home (C19). Every number goes through the kusi widgets' formatter
 * ([WidgetLogic.decimal], [WidgetLogic.glucose], [WidgetLogic.amountText]): the decimal comma in every language, as on
 * the watch and the widgets ("7,1", "1,25 U"). [locale] is kept for dates and day names only; [time] is the app's own
 * clock format (DateUtil.timeString: 24 h or 12 h as the phone is set), passed in so tests can fix it.
 */
class CalmFormat(val locale: Locale, val time: (Long) -> String) {

    /** The glucose value in the user's unit: one decimal in mmol/L, whole mg/dL */
    fun glucose(mgdl: Double, mmol: Boolean): String = WidgetLogic.glucose(mgdl, mmol)

    /** An axis label: "10", "3,9", "15" in mmol/L; "180", "70" in mg/dL */
    fun axis(mgdl: Double, mmol: Boolean): String {
        if (!mmol) return WidgetLogic.decimal(mgdl, 0)
        val v = mgdl / Constants.MMOLL_TO_MGDL
        return if (abs(v - v.roundToLong()) < 0.05) WidgetLogic.decimal(v, 0) else WidgetLogic.decimal(v, 1)
    }

    /** Active insulin, rates, a running bolus: two decimals ("1,25") */
    fun insulin(u: Double): String = WidgetLogic.decimal(u, 2)

    /** A bolus amount: one decimal where that is exact ("1,0", "4,2"), else two ("0,45") */
    fun bolus(u: Double): String = WidgetLogic.amountText(u)

    fun grams(g: Double): String = WidgetLogic.decimal(g, 0)

    /** A number with [decimals] places and the comma ("38,4") */
    fun number(v: Double, decimals: Int): String = WidgetLogic.decimal(v, decimals)

    /**
     * C19 / SF5: a text AAPS formats itself (the target "5.5", a range "5.0 - 6.0") with the decimal comma of every
     * other Calm home number; only the separator changes, never the value
     */
    fun stockNumbers(text: String): String = DECIMAL_POINT.replace(text, ",")

    /**
     * SF4: a text AAPS writes (the profile line "Default (130%) · 1 h 20 min") never breaks between a number and its
     * unit, nor inside a duration: non-breaking spaces there, the words unchanged
     */
    fun keepUnits(text: String): String = HOURS_MINUTES.replace(NUMBER_UNIT.replace(text, "$1\u00A0"), "$1\u00A0")

    /**
     * C19: the 5-minute delta from AAPS's number, in the user's unit: "+0,1", "−0,3" (a real minus), "+5", "−12";
     * a delta that rounds to zero is "±0,0" / "±0", never "−0".
     */
    fun delta(mgdl: Double, mmol: Boolean): String {
        val v = if (mmol) mgdl * Constants.MGDL_TO_MMOLL else mgdl
        val digits = if (mmol) 1 else 0
        val text = WidgetLogic.decimal(abs(v), digits)
        val zero = text.all { it == '0' || it == ',' }
        return when {
            zero  -> "±$text"
            v < 0 -> "−$text"
            else  -> "+$text"
        }
    }

    companion object {

        private val DECIMAL_POINT = Regex("(?<=\\d)\\.(?=\\d)")
        private val NUMBER_UNIT = Regex("(\\d) (?=(h|min|Min\\.|d|U|IE|g|%)(\\W|$))") // KUSI IF05: "IE" in German
        private val HOURS_MINUTES = Regex("(\\d\u00A0h) (?=\\d)")

        val Default = CalmFormat(Locale.getDefault()) { t ->
            java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(java.util.Date(t))
        }
    }
}

val LocalCalmFormat = staticCompositionLocalOf { CalmFormat.Default }

/** "9d", "1d 4h", "4h", "35 min" */
@Composable
@ReadOnlyComposable
fun spanText(ms: Long): String {
    val s = DeviceLife.span(ms)
    return when (DeviceLife.format(ms)) {
        DeviceLife.SpanFormat.DAYS       -> stringResource(R.string.kusi_calm_span_days, s.days.toInt())
        DeviceLife.SpanFormat.DAYS_HOURS -> stringResource(R.string.kusi_calm_span_days_hours, s.days.toInt(), s.hours.toInt())
        DeviceLife.SpanFormat.HOURS      -> stringResource(R.string.kusi_calm_span_hours, s.hours.toInt())
        DeviceLife.SpanFormat.MINUTES    -> stringResource(R.string.kusi_calm_span_minutes, s.minutes.toInt())
    }
}

/** "42 min", "2 h", "2 h 5 min" since [at] */
@Composable
@ReadOnlyComposable
fun agoText(at: Long, now: Long): String {
    val m = ((now - at).coerceAtLeast(0L)) / 60_000L
    return when {
        m < 60       -> stringResource(R.string.kusi_calm_ago_minutes, m.toInt())
        m % 60 == 0L -> stringResource(R.string.kusi_calm_ago_hours, (m / 60).toInt())
        else         -> stringResource(R.string.kusi_calm_ago_hours_minutes, (m / 60).toInt(), (m % 60).toInt())
    }
}

/**
 * Loop adoption 2: one age format for the rows and sheets, with the clock time where a delay starts to matter.
 * Under 1 min "just now"; 1–19 min "4 min ago"; 20 min to 4 h "23 min ago · at 14:12"; from 4 h the date and time
 * ("Sat 28.11. at 09:40").
 */
@Composable
@ReadOnlyComposable
fun ageText(at: Long, now: Long, f: CalmFormat): String {
    val m = ((now - at).coerceAtLeast(0L)) / 60_000L
    return when {
        m < 1        -> stringResource(R.string.kusi_calm_age_just_now)
        m < 20       -> stringResource(R.string.kusi_calm_age_min_ago, m.toInt())
        m < 4 * 60   -> stringResource(R.string.kusi_calm_age_min_ago_at, agoText(at, now), f.time(at))
        else         -> stringResource(
            R.string.kusi_calm_age_date_at,
            java.text.SimpleDateFormat("EEE dd.MM.", f.locale).format(java.util.Date(at)), f.time(at)
        )
    }
}
