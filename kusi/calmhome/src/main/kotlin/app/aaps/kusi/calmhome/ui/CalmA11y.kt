package app.aaps.kusi.calmhome.ui

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.DeviceLife
import app.aaps.kusi.calmhome.model.Hero
import app.aaps.kusi.calmhome.model.Meta

/**
 * Step 5: words for TalkBack and text that fits at a large font size (design §10 step 5).
 */

/**
 * One line of text that shrinks in steps down to [minSize] before it is cut, so a large phone font never clips a
 * label (beta: the font-200 renders of steps 2 and 3). [maxSize] is the design size.
 */
@Composable
fun FitText(
    text: String,
    color: Color,
    maxSize: TextUnit,
    modifier: Modifier = Modifier,
    minSize: TextUnit = (maxSize.value * 0.62f).sp,
    fontWeight: FontWeight? = null,
    maxLines: Int = 1,
    textAlign: TextAlign? = null
) {
    Text(
        text = text,
        modifier = modifier,
        color = color,
        fontWeight = fontWeight,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign,
        lineHeight = (maxSize.value * 1.15f).sp,
        autoSize = TextAutoSize.StepBased(minFontSize = minSize, maxFontSize = maxSize, stepSize = 0.5.sp)
    )
}

/** "1 day 4 hours", "4 hours", "35 minutes": [spanText] spoken */
@Composable
@ReadOnlyComposable
fun spokenSpan(ms: Long): String {
    val s = DeviceLife.span(ms)
    return when (DeviceLife.format(ms)) {
        DeviceLife.SpanFormat.DAYS       -> pluralStringResource(R.plurals.kusi_calm_a11y_days, s.days.toInt(), s.days.toInt())
        DeviceLife.SpanFormat.DAYS_HOURS ->
            pluralStringResource(R.plurals.kusi_calm_a11y_days, s.days.toInt(), s.days.toInt()) + " " +
                pluralStringResource(R.plurals.kusi_calm_a11y_hours, s.hours.toInt(), s.hours.toInt())
        DeviceLife.SpanFormat.HOURS      -> pluralStringResource(R.plurals.kusi_calm_a11y_hours, s.hours.toInt(), s.hours.toInt())
        DeviceLife.SpanFormat.MINUTES    -> pluralStringResource(R.plurals.kusi_calm_a11y_minutes, s.minutes.toInt(), s.minutes.toInt())
    }
}

/** "steady", "rising fast", … ; null without an arrow */
@Composable
@ReadOnlyComposable
fun spokenTrend(arrow: TrendArrow?): String? = when (arrow) {
    TrendArrow.FLAT                                   -> stringResource(R.string.kusi_calm_a11y_trend_flat)
    TrendArrow.FORTY_FIVE_UP                          -> stringResource(R.string.kusi_calm_a11y_trend_up_slow)
    TrendArrow.SINGLE_UP                              -> stringResource(R.string.kusi_calm_a11y_trend_up)
    TrendArrow.DOUBLE_UP, TrendArrow.TRIPLE_UP        -> stringResource(R.string.kusi_calm_a11y_trend_up_fast)
    TrendArrow.FORTY_FIVE_DOWN                        -> stringResource(R.string.kusi_calm_a11y_trend_down_slow)
    TrendArrow.SINGLE_DOWN                            -> stringResource(R.string.kusi_calm_a11y_trend_down)
    TrendArrow.DOUBLE_DOWN, TrendArrow.TRIPLE_DOWN    -> stringResource(R.string.kusi_calm_a11y_trend_down_fast)
    else                                              -> null
}

/** The hero's caption: "7,1 millimoles per litre, In range, steady, 1 minute ago" (design §10 step 5) */
@Composable
@ReadOnlyComposable
fun heroCaption(hero: Hero, meta: Meta, f: CalmFormat): String {
    val value = hero.glucoseMgdl?.let {
        f.glucose(it, hero.mmol) + " " + stringResource(if (hero.mmol) R.string.kusi_calm_a11y_unit_mmol else R.string.kusi_calm_a11y_unit_mgdl)
    } ?: stringResource(R.string.kusi_calm_a11y_no_glucose)
    val age = meta.ageMinutes?.let { m ->
        if (m < 1) stringResource(R.string.kusi_calm_age_now) else pluralStringResource(R.plurals.kusi_calm_a11y_minutes_ago, m.toInt(), m.toInt())
    }
    // re-panel 1603: "last value 6,2 millimoles per litre, looks frozen, 1 minute ago": never a trend, never "now"
    if (hero.frozen) return listOfNotNull(stringResource(R.string.kusi_calm_a11y_frozen, value), age).joinToString(", ")
    val word = meta.word?.let { stateWordText(it) }
    val trend = if (hero.arrowGrey) null else spokenTrend(hero.arrow)
    return listOfNotNull(value, word, trend, age).joinToString(", ")
}
