package app.aaps.kusi.calmhome.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import app.aaps.kusi.calmhome.model.Tone

/**
 * Calm home's own colours (the design's tokens, dark and light). Never colour alone: every tone comes with a word or
 * a shape. Contrast of text, text2 and the tones on bg / surface is at least 4,5:1 in both palettes.
 */
@Immutable
data class CalmColors(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val hair: Color,
    /** Redesign: the outline of quiet controls (the Full AAPS chip, More, the notes chip), a step above [hair] */
    val hair2: Color,
    val text: Color,
    val text2: Color,
    val text3: Color,
    val mint: Color,
    val amber: Color,
    val red: Color,
    val urgent: Color,
    val urgentInk: Color,
    val redSoft: Color,
    val amberSoft: Color,
    val blue: Color,
    val blueSoft: Color,
    val purple: Color,
    /**
     * C15: the 10 line, at least 3 : 1 on [bg] over the middle 60 % of the plot; redesign (D): it fades out towards both
     * ends like the Glass sparkline's band edges ([CurveMetrics.LINE_FADE])
     */
    val bandEdge: Color,
    val line: Color,
    /** C10: the decorative tint from 3,9 down to the plot floor */
    val lowTint: Color,
    // ---- redesign 29 Nov 2026 (D "Family"): the light of the lit number and the glass of the touch objects
    /** The in-range digits while the number is lit ([app.aaps.kusi.calmhome.model.CalmLight]); unlit they are [text] */
    val litDigits: Color = text,
    /** The tiny glow behind the lit digits: the range colour at this alpha, blurred [HeroLight.GLOW_RADIUS]; 0 = none */
    val glowAlpha: Float = 0f,
    /** The soft bloom behind the lit number: its peak alpha ([HeroLight.BLOOM_PEAK]); 0 = none */
    val bloomAlpha: Float = 0f,
    /** The Glass field by day: a faint vignette centred on the number, [fieldCentre] → [fieldMid] → [bg]; null = none */
    val fieldCentre: Color? = null,
    val fieldMid: Color? = null,
    /** Glass on the touch objects (capsule, Insulin, Target, the chips); null = the plain surface (the light palette) */
    val glass: CalmGlass? = null,
    /** The night palette (22:00 to 07:00): the watch AOD's black field and dimmer ink */
    val night: Boolean = false,
    /**
     * The solid base under the context row's soft fill ([soft]): the shared palette's field, never a design's (distinct
     * designs, review veto: a see-through row took Glass's aurora, and its red and amber rows read alike). A design's
     * palette slot keeps it ([CalmStyle.colorsFor]), so a row has the same fill in every design.
     */
    val rowBase: Color = bg
) {

    fun tone(t: Tone): Color = when (t) {
        Tone.NEUTRAL -> text
        Tone.OK      -> mint
        Tone.AMBER   -> amber
        Tone.RED     -> red
        Tone.URGENT  -> urgent
        Tone.GREY    -> text3
        Tone.BLUE    -> blue
        Tone.PURPLE  -> purple
    }

    /**
     * Soft background of a context row in [t]: opaque, the soft tone mixed over [rowBase], so whatever lies behind the
     * row (Glass's aurora, Orbit's space) never tints it and red and amber rows stay apart in every design
     */
    fun soft(t: Tone): Color = when (t) {
        Tone.RED, Tone.URGENT -> redSoft.compositeOver(rowBase)
        Tone.AMBER            -> amberSoft.compositeOver(rowBase)
        Tone.BLUE             -> blueSoft.compositeOver(rowBase)
        else                  -> surface
    }
}

/**
 * The light of the lit number (redesign, D/SPEC R2.1 and R2.6). The owner has not decided two of these (RESULT.md):
 * the digits and the bloom's strength; each is one constant here.
 */
object HeroLight {

    /**
     * Owner's open point 2 (RESULT.md, D/SPEC R2.8 #1): the Glass face's pale-mint digits (D's default). **The neutral
     * white variant is this one line: set it to false** and the lit digits are the palette's [CalmColors.text], with
     * everything else unchanged (render `S1w_variant_white_digits.png`).
     */
    const val PALE_MINT_DIGITS = true

    /** The Glass face's IN_DIGIT_COL (wear GlassWatchface), by day */
    val PALE_MINT = Color(0xFFCFF5E4)

    /** The same, dimmer at night (D: `#BADDCD`) */
    val PALE_MINT_NIGHT = Color(0xFFBADDCD)

    /**
     * Owner's open point 3: the bloom's peak, 11 % (D's default). Fallback if it reads as a spotlight on the S24's
     * OLED: 0.08f (8 %).
     */
    const val BLOOM_PEAK = 0.11f

    /** At night the bloom is 5 % (D: `--bp:.05`) */
    const val BLOOM_PEAK_NIGHT = 0.05f

    /** The bloom's size: one soft ellipse, the Glass face's two blurred ellipses folded into one (252 × 180 dp) */
    val BLOOM_W = 252.dp
    val BLOOM_H = 180.dp

    /** The bloom's fall-off (share of the peak at 0, 28, 56, 80 and 100 % of the radius) */
    val BLOOM_STOPS = floatArrayOf(0f, 0.28f, 0.56f, 0.80f, 1f)
    val BLOOM_SHARES = floatArrayOf(1f, 0.78f, 0.42f, 0.14f, 0f)

    /** The tiny glow: a text shadow of 12 dp at 30 % of the range colour (16 % at night) */
    val GLOW_RADIUS = 12.dp
    const val GLOW_ALPHA = 0.30f
    const val GLOW_ALPHA_NIGHT = 0.16f

    /** The Glass field (by day only): radii 260 × 220 dp, centred on the number, centre → mid at 45 % → the background */
    val FIELD_W = 260.dp
    val FIELD_H = 220.dp
    val FIELD_STOPS = floatArrayOf(0f, 0.45f, 1f)
}

object CalmPalette {

    val Dark = CalmColors(
        dark = true,
        bg = Color(0xFF07080B),
        surface = Color(0xFF16181E),
        surface2 = Color(0xFF1F222A),
        hair = Color(0x14FFFFFF),
        hair2 = Color(0x29FFFFFF),
        text = Color(0xFFF3F5F8),
        text2 = Color(0xFFA9B0BD),
        text3 = Color(0xFF7E8696),
        mint = Color(0xFF52DCA4),
        amber = Color(0xFFFFB547),
        red = Color(0xFFFF6E5C),
        urgent = Color(0xFFA81B33),
        urgentInk = Color(0xFFFFFFFF),
        redSoft = Color(0x21FF6E5C),
        amberSoft = Color(0x1FFFB547),
        blue = Color(0xFF78BCFF),
        blueSoft = Color(0x2178BCFF),
        purple = Color(0xFFB9A3FF),
        // redesign (D): the 10 line is a neutral hairline (mint means "lit"), still at least 3 : 1 on bg (C15)
        bandEdge = Color(0xFF5E6470),
        line = Color(0xFFE9EDF3),
        lowTint = Color(0x14FF6E5C),
        litDigits = if (HeroLight.PALE_MINT_DIGITS) HeroLight.PALE_MINT else Color(0xFFF3F5F8),
        glowAlpha = HeroLight.GLOW_ALPHA,
        bloomAlpha = HeroLight.BLOOM_PEAK,
        fieldCentre = Color(0xFF0D101C),
        fieldMid = Color(0xFF0A0C14),
        // D/SPEC R2.1: fill white 8,8 → 3,0 %, a 1 dp edge at 11,5 %, the top highlight at 34 %
        glass = CalmGlass(top = Color(0x16FFFFFF), bottom = Color(0x08FFFFFF), edge = Color(0x1DFFFFFF), highlight = Color(0x57FFFFFF))
    )

    /**
     * The night palette, 22:00 to 07:00 (D/SPEC R2.2 #14, BRIEF §7 "Always-on"): the watch AOD's black field, dimmer
     * ink (text3 still at least 4,5 : 1 on black), the dimmer pale mint, a dimmer 10 line (3 : 1), the glow and the
     * glass at half strength, the bloom at 5 %, no field. The urgent shapes keep their colour.
     */
    val Night = Dark.copy(
        night = true,
        bg = Color(0xFF000000),
        rowBase = Color(0xFF000000),
        surface = Color(0xFF0F1115),
        surface2 = Color(0xFF15181D),
        hair = Color(0x12FFFFFF),
        hair2 = Color(0x1FFFFFFF),
        text = Color(0xFFE4E7EC),
        text2 = Color(0xFF9AA1AE),
        text3 = Color(0xFF7A8292),
        // the 10 line dims at night too (3,0 : 1 on black, C15)
        bandEdge = Color(0xFF555A64),
        line = Color(0xFFC9CED6),
        litDigits = if (HeroLight.PALE_MINT_DIGITS) HeroLight.PALE_MINT_NIGHT else Color(0xFFE4E7EC),
        glowAlpha = HeroLight.GLOW_ALPHA_NIGHT,
        bloomAlpha = HeroLight.BLOOM_PEAK_NIGHT,
        fieldCentre = null,
        fieldMid = null,
        glass = CalmGlass(top = Color(0x0CFFFFFF), bottom = Color(0x04FFFFFF), edge = Color(0x12FFFFFF), highlight = Color(0x27FFFFFF))
    )

    val Light = CalmColors(
        dark = false,
        bg = Color(0xFFF2F3F6),
        surface = Color(0xFFFFFFFF),
        surface2 = Color(0xFFF6F7F9),
        hair = Color(0x1A0E1116),
        hair2 = Color(0x330E1116),
        text = Color(0xFF0E1116),
        text2 = Color(0xFF4A5260),
        text3 = Color(0xFF646C7A),
        mint = Color(0xFF087F52),
        amber = Color(0xFF985600),
        red = Color(0xFFC4301B),
        urgent = Color(0xFFC4301B),
        urgentInk = Color(0xFFFFFFFF),
        redSoft = Color(0x1FC4301B),
        amberSoft = Color(0x1F985600),
        blue = Color(0xFF1866C8),
        blueSoft = Color(0x1A1866C8),
        purple = Color(0xFF6A46D6),
        bandEdge = Color(0xFF4F8F75),
        line = Color(0xFF1A1F27),
        lowTint = Color(0x14C4301B)
    )

    /** "Dark at night": from 22:00 to 07:00 */
    const val NIGHT_FROM_HOUR = 22
    const val NIGHT_TO_HOUR = 7

    fun isNight(hourOfDay: Int): Boolean = hourOfDay >= NIGHT_FROM_HOUR || hourOfDay < NIGHT_TO_HOUR

    /**
     * Dark when the app is dark, or at night with "Dark at night" on; redesign: every dark screen between 22:00 and
     * 07:00 is the [Night] palette (D's AOD look at night)
     */
    fun pick(appDark: Boolean, darkAtNight: Boolean, hourOfDay: Int): CalmColors = when {
        isNight(hourOfDay) && (appDark || darkAtNight) -> Night
        appDark                                        -> Dark
        else                                           -> Light
    }
}

val LocalCalmColors = staticCompositionLocalOf { CalmPalette.Dark }

/** C28: the palette swap cross-fades this long (instant with Android's "Remove animations", animator scale 0) */
const val PALETTE_FADE_MS = 300

/** [target] with every colour animated towards it over [PALETTE_FADE_MS]; [CalmColors.dark] switches at once */
@Composable
fun animatedCalmColors(target: CalmColors): CalmColors {
    @Composable
    fun a(c: Color): Color = animateColorAsState(c, tween(PALETTE_FADE_MS), label = "calm_palette").value
    return CalmColors(
        dark = target.dark, bg = a(target.bg), surface = a(target.surface), surface2 = a(target.surface2), hair = a(target.hair), hair2 = a(target.hair2),
        text = a(target.text), text2 = a(target.text2), text3 = a(target.text3), mint = a(target.mint), amber = a(target.amber),
        red = a(target.red), urgent = a(target.urgent), urgentInk = a(target.urgentInk), redSoft = a(target.redSoft),
        amberSoft = a(target.amberSoft), blue = a(target.blue), blueSoft = a(target.blueSoft), purple = a(target.purple),
        bandEdge = a(target.bandEdge), line = a(target.line), lowTint = a(target.lowTint),
        litDigits = a(target.litDigits), glowAlpha = target.glowAlpha, bloomAlpha = target.bloomAlpha,
        fieldCentre = target.fieldCentre, fieldMid = target.fieldMid, glass = target.glass, night = target.night,
        rowBase = a(target.rowBase)
    )
}
