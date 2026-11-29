package app.aaps.kusi.calmhome.ui.sheets

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.CalmLight
import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.calmhome.model.HeroKind
import app.aaps.kusi.calmhome.model.StateWord
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import app.aaps.kusi.calmhome.ui.LocalCalmFormat
import app.aaps.kusi.calmhome.ui.TrendArrowView
import app.aaps.kusi.calmhome.ui.agoText
import app.aaps.kusi.calmhome.ui.stateWordText
import app.aaps.kusi.calmhome.ui.ttValue

/**
 * The cells of the sheets' context strip, from the same [CalmHomeState] the home screen shows: the reading with its
 * arrow, state word and age, active insulin, active carbs, the last bolus. Every sheet has the glucose cell. Display
 * only.
 */
object StripCells {

    /** The glucose cell's sub-line: the word and the time each on a line, either may wrap once at a large font */
    const val SUB_LINES = 4

    /** The strip cell of the glucose cell, for tests */
    const val GLUCOSE_TAG = "calm_strip_glucose"

    /**
     * The reading as the hero shows it, small: the value with its arrow, and the state word with the age in the sub
     * line. LOW is outlined, URGENT LOW filled, stale grey with the red strike, so a sheet over the screen never shows a
     * low or old glucose by colour alone (§4.2, §7).
     */
    @Composable
    fun glucose(state: CalmHomeState): StripCell {
        val c = LocalCalmColors.current
        val f = LocalCalmFormat.current
        val hero = state.hero
        val label = stringResource(R.string.kusi_calm_strip_glucose)
        // "LOW / 1 min ago", "NO DATA / 14:12": the word of the meta line (not "In range": the calm case stays quiet), on a
        // line of its own above the time, so "KEINE DATEN" in a quarter-width cell at font 1,3 wraps instead of being cut
        val word = state.meta.word?.takeIf { it != StateWord.IN_RANGE }?.let { stateWordText(it) }
        val lowish = hero.range == GlucoseRange.LOW || hero.range == GlucoseRange.URGENT_LOW
        val wordColor = when {
            lowish                               -> c.red
            word == null                         -> null
            hero.range == GlucoseRange.ABOVE || hero.range == GlucoseRange.HIGH -> c.amber
            else                                 -> c.text2
        }
        return when (hero.kind) {
            HeroKind.NO_DATA -> StripCell(
                label, "– –", c.text3,
                sub = listOfNotNull(word, state.meta.lastReadingAt?.let { f.time(it) }).joinToString("\n").ifEmpty { null }, subLines = SUB_LINES,
                subColor = wordColor, subStrong = word != null, tag = GLUCOSE_TAG
            )

            HeroKind.STALE   -> StripCell(
                label, hero.glucoseMgdl?.let { f.glucose(it, hero.mmol) } ?: "– –", c.text3,
                sub = listOfNotNull(word, state.meta.lastReadingAt?.let { f.time(it) }).joinToString("\n").ifEmpty { null }, subLines = SUB_LINES,
                strike = c.red, subColor = wordColor, subStrong = word != null, tag = GLUCOSE_TAG
            )

            else             -> {
                val urgent = hero.kind == HeroKind.URGENT_BLOCK
                val color = when {
                    urgent                                         -> c.urgentInk
                    lowish                                         -> c.red
                    // re-panel 1603: grey as on the home screen, with its word "FROZEN?" in the sub line
                    hero.frozen                                    -> c.text3
                    hero.range == GlucoseRange.ABOVE || hero.range == GlucoseRange.HIGH -> c.amber
                    else                                           -> c.text
                }
                // mint only while the number is lit (CalmLight: "mint = fresh and fine"), as on the home screen
                val arrowColor = when {
                    hero.arrowGrey                            -> c.text3
                    hero.range == GlucoseRange.IN_RANGE       -> if (CalmLight.lit(state)) c.mint else c.text2
                    lowish                                    -> c.red
                    else                                      -> color
                }
                val age = state.meta.ageMinutes?.let { if (it < 1) stringResource(R.string.kusi_calm_age_now) else stringResource(R.string.kusi_calm_age_minutes, it.toInt()) }
                StripCell(
                    label, hero.glucoseMgdl?.let { f.glucose(it, hero.mmol) } ?: "– –", color,
                    sub = listOfNotNull(word, age).joinToString("\n").ifEmpty { null }, subLines = SUB_LINES,
                    extra = hero.arrow?.let { a -> @Composable { TrendArrowView(a, arrowColor, 18.dp) } },
                    valueEdge = if (hero.kind == HeroKind.LOW_TILE) c.red else if (urgent && c.dark) c.red else null,
                    valueFill = if (urgent) c.urgent else null,
                    subColor = wordColor, subStrong = word != null, tag = GLUCOSE_TAG
                )
            }
        }
    }

    @Composable
    fun insulin(state: CalmHomeState): StripCell = StripCell(
        stringResource(R.string.kusi_calm_strip_insulin), LocalCalmFormat.current.insulin(state.facts.iob),
        unit = stringResource(R.string.kusi_calm_unit_u), sub = stringResource(R.string.kusi_calm_strip_active)
    )

    /** Active carbs; for 15 min after a carbs entry the stored entry as the sub-line (Loop adoption 6: "45 g · 3 min") */
    @Composable
    fun carbs(state: CalmHomeState): StripCell {
        val f = LocalCalmFormat.current
        val trace = state.facts.carbsTrace
        return StripCell(
            stringResource(R.string.kusi_calm_strip_carbs), f.grams(state.facts.cobAll ?: 0.0),
            unit = stringResource(R.string.kusi_calm_unit_g),
            sub = trace?.let { stringResource(R.string.kusi_calm_strip_carbs_entered, f.grams(it.grams), agoText(it.at, state.now)) }
                ?: stringResource(R.string.kusi_calm_strip_active),
            tag = CARBS_TAG
        )
    }

    const val CARBS_TAG = "calm_strip_carbs"

    /** "Target now 5,5 · profile", or the running TT in purple with its end */
    @Composable
    fun targetNow(state: CalmHomeState): StripCell {
        val c = LocalCalmColors.current
        val f = LocalCalmFormat.current
        val label = stringResource(R.string.kusi_calm_tt_strip_now)
        val tt = state.target.running
        return when {
            tt != null                            -> StripCell(label, f.ttValue(tt, state.hero.mmol), c.purple, sub = tt.end?.let { f.time(it) })
            state.target.profileTargetMgdl != null -> StripCell(
                label, f.glucose(state.target.profileTargetMgdl, state.hero.mmol), sub = stringResource(R.string.kusi_calm_tt_strip_profile)
            )
            else                                  -> StripCell(label, state.facts.target.ifEmpty { "– –" })
        }
    }

    @Composable
    fun lastBolus(state: CalmHomeState): StripCell {
        val f = LocalCalmFormat.current
        val b = state.facts.lastBolus
        val label = stringResource(R.string.kusi_calm_strip_last_bolus)
        return if (b == null) StripCell(label, stringResource(R.string.kusi_calm_strip_none), LocalCalmColors.current.text2)
        else StripCell(label, f.bolus(b.amount), unit = stringResource(R.string.kusi_calm_unit_u), sub = agoText(b.at, state.now))
    }
}
