package app.aaps.kusi.calmhome.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.MultiContentMeasurePolicy
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.CalmLight
import app.aaps.kusi.calmhome.model.CalmQuiet
import app.aaps.kusi.calmhome.model.CurveModel
import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.calmhome.model.Hero
import app.aaps.kusi.calmhome.model.HeroKind
import app.aaps.kusi.calmhome.model.Meta
import app.aaps.kusi.calmhome.model.StateWord
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The ring's shapes in A "Halo" (A/SPEC round 2): the shape ladder of the alarms, so a state is never told by colour
 * alone (DESIGN_AND_PLAN §7). The state word stays inside the ring in every shape.
 */
enum class HaloRing(internal val form: HeroForm) {

    /** Calm (in range or above): the watch ring, open at the bottom: track, band arc, value arc and the knob at the value */
    OPEN(HeroForm.CALM),

    /**
     * LOW: the watch's track closes into a 10 dp vermilion circle with the two black threshold cuts and a faint red tint
     * inside, no knob, the LOW pill inside (review F3: Halo's own low, never Orbit's hairline)
     */
    CLOSED(HeroForm.LOW),

    /**
     * URGENT LOW: the ring fills, a deep-red disc inside the closed 10 dp vermilion track with a 4 dp gap of the field
     * between them (review F3), the white number and URGENT LOW pill inside
     */
    FILLED(HeroForm.URGENT),

    /** Stale, no data or frozen: the ring turns to grey beads along its 270°, no arc, no knob (an old value never sits on a live dial) */
    DASHED(HeroForm.OLD)
}

/**
 * A "Halo" (DISTINCT SPEC §5, the owner's Halo watch face on the phone, `wear/.../HaloWatchface.kt`): a big watch ring is
 * the hero. A 10 dp track open at the bottom (the watch's 40–300 mg/dL scale from 7:30, 270°), the band arc where 3,9–10
 * lies with the watch's two black threshold cuts, the value arc from 7:30 to the knob, and a white knob with a coloured
 * dot at the value. The number (76 dp) sits inside the ring, the arrow under it, the words under the arrow.
 *
 * Material and light ([CalmLight]): the ring, the band arc, the value arc in neutral grey and the knob are drawn always,
 * so Halo stays itself when unlit. Only while lit: the value arc's blue → mint gradient, the knob's mint dot, the
 * watch's mint backdrop behind the ring (10 %) and the pale-mint digits with their glow. No glow on the ring, no trend
 * tail (the curve shows the trend). HIGH draws the arc amber; above range keeps the grey arc with an amber knob dot.
 *
 * Abnormal states change the ring's shape ([HaloRing], [ring]): LOW closes it (the 10 dp track with its threshold cuts),
 * URGENT LOW fills it (a disc inside the closed track), stale, no data and frozen turn it to beads. Where a LOW or URGENT
 * LOW ring would draw its digits smaller than Family's (an URGENT banner over a low in a tight frame), it gives way to
 * the shared alarm form ([SharedAlarmHero]). With an URGENT banner the calm ring stays compact (R 84, 8 dp track, unlit) while the fit
 * gives it R ≥ 72 ([SHRINK_COMPACT]), else it steps aside to the bare number; a closed, filled or beaded ring is the
 * safety shape and stays.
 *
 * Fit (measured, never a per-state flag): the ring shrinks to [SHRINK] of its radius; then the open ring gives way to the
 * bare number (number and arrow on one line, the words under it at full size), whose number goes down to the fit floor;
 * a safety ring stays: it packs its stack, then is drawn smaller as a whole down to the floor, as Family draws its LOW
 * tile and URGENT LOW block. Only a beaded ring that does not fit even then gives way to the bare number. [HaloGeometry].
 *
 * Display only: the ring is not a control (no tap of its own, no drag, nothing sent).
 */
object Halo {

    /** The watch's ring (HaloFaceLogic): start at 135° (7:30), sweep 270°, open at the bottom */
    const val START = 135f
    const val SWEEP = 270f

    /** The watch's linear scale, 40–300 mg/dL (2,2–16,7 mmol/L) */
    const val SCALE_MIN_MGDL = 40.0
    const val SCALE_MAX_MGDL = 300.0

    /** The ring's centre line: R 108 around the 76 dp number (236 dp drawing box, 61 % of the width); R 84 at 60 dp */
    const val R_SHARE = 108f / 76f

    /** URGENT LOW: the closed track at the dial's R 108 around the 76 dp number, the disc inside it (R 99) */
    const val DISC_SHARE = 108f / 76f

    /** The ring may shrink to this share of its radius before anything else gives way */
    const val SHRINK = 0.76f

    /** Under an URGENT banner the compact calm ring (R 84) stays while the fit gives it R ≥ 72, else the bare number */
    const val SHRINK_COMPACT = 72f / 84f

    /** The digits' centre, the arrow's centre and the words' centre below the ring's centre, in R (DISTINCT SPEC §5) */
    const val DIGITS_AT = -0.15f
    const val ARROW_AT = 0.39f
    const val WORD_AT = 0.62f

    /** Without an arrow (stale, no data, frozen) the words take the arrow's and the word's slot together */
    const val WORDS_AT = 0.45f

    /** The URGENT LOW pill inside the disc */
    const val DISC_WORD_AT = 0.46f

    /** sin 45°: how far below the centre the open ring's tips are, in R */
    const val TIPS = 0.7071f

    // ---- strokes (dp)
    /** The watch's track: 10 dp (8 dp compact, under a banner), round caps; the band and the value arc on it */
    val TRACK: Dp = 10.dp
    val TRACK_COMPACT: Dp = 8.dp

    /** The two threshold cuts at 3,9 and 10: 2 dp in the field's colour, ± [CUT_REACH] × the stroke across the ring */
    val CUT: Dp = 2.dp
    const val CUT_REACH = 0.7f

    /** The knob: a white disc r 7, a 2,5 dp ring of the field around it, a coloured dot r 3,3 in it */
    val KNOB_R: Dp = 7.dp
    val KNOB_RING: Dp = 2.5.dp
    val KNOB_DOT: Dp = 3.3.dp

    /** The drawing margin outside the ring's centre line: the knob with its ring (9,5 dp) and a hair */
    val KNOB_CUT: Dp = 10.dp

    /** LOW: the closed track, as wide as the watch's (review F3), with the threshold cuts */
    val LOW_STROKE: Dp = 10.dp

    /** URGENT LOW: the closed track around the disc, and the gap of the field between them (review F3) */
    val URGENT_RING: Dp = 10.dp
    val URGENT_GAP: Dp = 4.dp

    /** LOW: the red tint inside the closed ring */
    const val LOW_TINT = 0.08f

    /** Stale, no data, frozen: 4 dp beads every 10 dp along the 270° arc */
    val BEAD: Dp = 4.dp
    val BEAD_STEP: Dp = 10.dp

    /** The watch's backdrop behind the ring while lit: radial mint from the centre to R + this */
    val BACKDROP_REACH: Dp = 14.dp

    // ---- space
    /** Digits and words keep at least this far inside the ring's stroke */
    val INSET: Dp = 6.dp

    /** Around the ring */
    val PAD: Dp = 8.dp

    /** Number → arrow under it; arrow (or number) → words */
    val GAP_ARROW: Dp = 4.dp
    val GAP_WORDS: Dp = 6.dp

    /** Between two lines of words */
    val WORD_LINE_GAP: Dp = 2.dp

    /** Between two words on one line (under the bare number) */
    val WORD_ITEM_GAP: Dp = 12.dp

    /** The bare number (the ring gave way): number line → words, as D's hero group */
    val GAP_BARE: Dp = 4.dp

    const val DISC_ALPHA = 0.90f

    /** A's glow is 26 % against D's 30 %: a share of the palette's */
    const val GLOW_SHARE = 0.26f / 0.30f

    /** The metrics A's hero is laid out with for [ring] ([HaloPolicy]): open bottom for the dial and the beads */
    internal fun metrics(ring: HaloRing, compact: Boolean = false): RingMetrics = RingMetrics(
        stroke = when (ring) {
            HaloRing.OPEN   -> if (compact) TRACK_COMPACT else TRACK
            HaloRing.CLOSED -> LOW_STROKE
            // the content keeps inside the disc: the track's inner half and the gap
            HaloRing.FILLED -> URGENT_RING + URGENT_GAP * 2
            HaloRing.DASHED -> BEAD
        },
        pad = PAD, cut = KNOB_CUT, inset = INSET, gapArrow = GAP_ARROW, gapWords = GAP_WORDS, gapBare = GAP_BARE,
        openBottom = ring == HaloRing.OPEN || ring == HaloRing.DASHED, centred = false,
        shrink = if (compact && ring == HaloRing.OPEN) SHRINK_COMPACT else SHRINK
    )

    /** The ring's angle for [mgdl] (degrees, 0 = 3 o'clock, clockwise), clamped to the scale */
    fun angle(mgdl: Double): Float {
        val f = ((mgdl - SCALE_MIN_MGDL) / (SCALE_MAX_MGDL - SCALE_MIN_MGDL)).coerceIn(0.0, 1.0)
        return START + (f * SWEEP).toFloat()
    }

    /** The band arc: 3,9–10 (the curve's band), as start angle and sweep */
    val TARGET_FROM: Float get() = angle(CurveModel.BAND_LOW_MGDL)
    val TARGET_SWEEP: Float get() = angle(CurveModel.BAND_HIGH_MGDL) - angle(CurveModel.BAND_LOW_MGDL)

    /**
     * The ring for [hero], null = no ring (the bare number). [banner]: an URGENT banner owns the top; the calm ring stays
     * compact and unlit (distinct designs: the identity stays), and the fit lets it give way to the bare number first
     * ([SHRINK_COMPACT]); the safety shapes stay.
     */
    fun ring(hero: Hero, banner: Boolean): HaloRing? = when (hero.kind) {
        HeroKind.URGENT_BLOCK         -> HaloRing.FILLED
        HeroKind.LOW_TILE             -> HaloRing.CLOSED
        HeroKind.STALE, HeroKind.NO_DATA -> HaloRing.DASHED
        HeroKind.NUMBER               -> when {
            // re-panel 1603: a frozen value never looks fresh; no value = no knob to place
            hero.frozen || hero.glucoseMgdl == null -> HaloRing.DASHED
            else                                    -> HaloRing.OPEN
        }
    }

    /** How the value arc is drawn: the lit gradient, neutral grey (unlit, above range), amber (HIGH) */
    internal enum class Arc { LIT, GREY, AMBER }

    /** The value arc for [hero] while [lit] */
    internal fun arc(hero: Hero, lit: Boolean): Arc = when {
        hero.range == GlucoseRange.HIGH -> Arc.AMBER
        lit                             -> Arc.LIT
        else                            -> Arc.GREY
    }

    /** The knob's dot: mint while lit, grey while no insulin flows, amber above range, else the unlit grey */
    internal fun knobDot(c: CalmColors, hero: Hero, lit: Boolean): Color = when {
        hero.arrowGrey                                                       -> c.text3
        hero.range == GlucoseRange.ABOVE || hero.range == GlucoseRange.HIGH -> c.amber
        lit                                                                  -> c.mint
        else                                                                 -> HaloInk.KNOB_DOT_UNLIT
    }
}

/**
 * Halo's ink per palette (DISTINCT SPEC §5 ring tokens and controls): the watch's colours on dark, dimmer at night,
 * their light counterparts by day in the light palette. Material only: never a safety tone.
 */
internal object HaloInk {

    private fun pick(c: CalmColors, dark: Long, night: Long, light: Long) = Color(if (!c.dark) light else if (c.night) night else dark)

    /** The field: pure black (the watch's), the light palette a cool paper */
    fun palette(c: CalmColors): CalmColors = c.copy(bg = pick(c, 0xFF000000, 0xFF000000, 0xFFF5F6F8))

    fun track(c: CalmColors) = pick(c, 0xFF1E2228, 0xFF14171C, 0xFFDFE3E9)
    fun band(c: CalmColors) = pick(c, 0xFF1C3E30, 0xFF13281E, 0xFFCDE9DA)
    fun arcFrom(c: CalmColors) = pick(c, 0xFF286EBE, 0xFF1F5596, 0xFF1866C8)
    fun arcTo(c: CalmColors) = pick(c, 0xFF52DCA4, 0xFF3FAE83, 0xFF087F52)
    fun arcGrey(c: CalmColors) = pick(c, 0xFF5E6573, 0xFF4A505C, 0xFF9AA1AE)
    fun knob(c: CalmColors) = pick(c, 0xFFFFFFFF, 0xFFE4E7EC, 0xFFFFFFFF)

    /** The knob's dot while unlit in range */
    val KNOB_DOT_UNLIT = Color(0xFF8A93A8)

    /** The beads (stale, no data, frozen): 60 % (80 % in the light palette) */
    fun bead(c: CalmColors) = KNOB_DOT_UNLIT.copy(alpha = if (c.dark) 0.60f else 0.80f)

    /** The backdrop behind the lit ring: 10 % by day, 6 % at night, none in the light palette (no light there) */
    fun backdropAlpha(c: CalmColors) = if (!c.dark) 0f else if (c.night) 0.06f else 0.10f

    /** The solid graphite of the buttons, the capsule and the chips (the chips quieter than the buttons) */
    fun solid(c: CalmColors, role: ControlRole): Color = when (role) {
        ControlRole.BUTTON  -> pick(c, 0xFF1C1F25, 0xFF121418, 0xFFE3E7EC)
        ControlRole.CAPSULE -> pick(c, 0xFF1A1D22, 0xFF111317, 0xFFE3E7EC)
        ControlRole.CHIP    -> pick(c, 0xFF15171B, 0xFF0E1013, 0xFFE8EBEF)
    }

    /** The curve's band lane: its moss while the reading is fresh and not low, track grey otherwise (no moss under an old value or a low) */
    fun lane(c: CalmColors, quiet: Boolean) = if (quiet) track(c) else band(c)
}

/** The ring's test tag, one per shape */
internal fun haloTag(ring: HaloRing): String = "${CalmTags.HALO}_${ring.name.lowercase()}"

// ---------------------------------------------------------------- geometry (pure, px)

/**
 * The sizes A's hero is laid out from, in px: the digits (for [HaloRing.FILLED] the digits with their arrow on one
 * line), the arrow under them (0 = none), the words stacked (0 = none) and under the bare number ([bareWordsH]: on one
 * line when the width allows), the nominal radius at full size, and the spacing. [digitsEm]: the digits' font size
 * (their line box is taller, the font's ascent and descent; [HaloGeometry] stacks the size and fits the ink).
 */
internal data class HaloBoxes(
    val ring: HaloRing,
    val digitsW: Float, val digitsH: Float,
    val arrowW: Float, val arrowH: Float,
    val wordsW: Float, val wordsH: Float,
    val rNom: Float,
    val maxR: Float,
    val inset: Float, val pad: Float, val stroke: Float, val knobCut: Float,
    val gapArrow: Float, val gapWords: Float, val gapBare: Float, val arrowGap: Float,
    val bareWordsH: Float = wordsH,
    /** The ring is open at the bottom (A's dial and dashed ring): words may sit below its tips. C's orbit: never */
    val openBottom: Boolean = ring == HaloRing.OPEN || ring == HaloRing.DASHED,
    /** Number, arrow and words always as one stack centred in the ring (C's orbit); A: at its positions in R */
    val centred: Boolean = false,
    /**
     * A dashed ring is kept where the middle parks the hero for the full curve ([HaloGeometry.reportedMin]). C under an
     * URGENT banner: false, so the middle's model of the hero reaches the compact number and the curve's summary line
     * is never dropped for the dashed orbit (C/SPEC fit order: the curve's strip before the orbit's compact form)
     */
    val keepDashed: Boolean = true,
    val digitsEm: Float = digitsH,
    /** How far the ring may shrink before it packs or gives way ([RingMetrics.shrink]) */
    val shrink: Float = Halo.SHRINK
)

/**
 * What a ring hero is laid out with ([HaloPolicy], [HaloGeometry]): the stroke, the pad around the ring, the drawing
 * margin outside the radius ([cut]: A's knob cut, C's rim), the inset of the content from the stroke, the gaps, and the
 * ring's form ([openBottom], [centred]). A: [Halo.metrics]; C "Orbit": [Orbit.metrics].
 */
@Immutable
internal data class RingMetrics(
    val stroke: Dp, val pad: Dp, val cut: Dp, val inset: Dp,
    val gapArrow: Dp, val gapWords: Dp, val gapBare: Dp,
    val openBottom: Boolean, val centred: Boolean, val keepDashed: Boolean = true,
    /** the share of its radius the ring may shrink to in the fit (A's compact ring under a banner: R ≥ 72 of 84) */
    val shrink: Float = Halo.SHRINK
)

/**
 * One way to lay A's hero out: [ringed] (or the bare number), the number's [scale], the ring's radius [r] and centre
 * [cy], the [height], and where the digits, the arrow (bare: [arrowDx] right of the axis) and the words go. [whole]: the
 * form drawn smaller as a whole (ring, number and words, around the top centre), as Family draws its LOW tile and URGENT
 * LOW block when the room is short; all other values are before it.
 */
internal data class HaloForm(
    val ringed: Boolean, val scale: Float, val r: Float, val cy: Float, val height: Float,
    val digitsCy: Float, val arrowDx: Float, val arrowCy: Float, val wordsTop: Float, val whole: Float = 1f
) {

    /** The height it takes on the screen */
    val drawnHeight: Float get() = height * whole
}

internal object HaloGeometry {

    private const val SQRT2 = 1.4142135f

    /** Float slack when a height is compared with the floor share it was computed from */
    private const val EPS = 1e-4f

    /** Float slack of the fit: a part that [slide] put exactly on the circle fits */
    private const val FIT_EPS = 0.01f

    private val HaloBoxes.open get() = openBottom
    private val HaloBoxes.hasArrow get() = arrowH > 0f
    private val HaloBoxes.hasWords get() = wordsH > 0f

    /**
     * The digits' ink, measured on the hero font (Roboto Medium, tabular, 56–72 dp): the cap height is [INK_CAP] of the
     * size, its centre [INK_RAISE] of the size above the line box's centre, and at least [INK_SIDE] of the size of side
     * bearing stays clear on each side. The fit tests this box, not the line box (review fix: the line box's empty
     * corners grew the URGENT LOW disc to R 98 and made C's orbit grow with the value). Comma and dash sit inside it.
     */
    const val INK_CAP = 0.72f
    const val INK_RAISE = 0.02f
    const val INK_SIDE = 0.025f

    /**
     * The digits' line box as the stack counts it: trimmed to the size (the specs' line height 1, 64 dp at 64 dp), centred
     * on the text's own line box (1,17 × the size: ascent and descent). So the arrow and the words sit where the specs
     * put them (A/SPEC §11: the arrow's centre at 0,345 R; C/SPEC §4: 164–228, arrow 234–261)
     */
    private val HaloBoxes.dStack get() = min(digitsH, digitsEm)

    /** The digits' ink box at scale [s] around the line centre [cy]: half its width, its top and its bottom */
    private fun HaloBoxes.ink(s: Float, cy: Float): Triple<Float, Float, Float> {
        val em = digitsEm * s
        val half = max(0f, digitsW * s / 2f - INK_SIDE * em)
        val centre = cy - INK_RAISE * em
        return Triple(half, centre - INK_CAP * em / 2f, centre + INK_CAP * em / 2f)
    }

    /**
     * The ring form at number scale [s] and radius [r]. [packed]: the number, arrow and words as one stack centred in
     * the ring (how a safety ring holds words that do not shrink once its number does; C's orbit always,
     * [HaloBoxes.centred]); otherwise at the spec's positions in R (A/SPEC §11), pushed down only where they would overlap.
     */
    fun ringForm(b: HaloBoxes, s: Float, r: Float, packed: Boolean = false): HaloForm {
        val dH = b.dStack * s
        val aH = b.arrowH * s
        // the ring's drawing box is r + knobCut around the centre, [pad] above it
        val cy = b.pad + b.knobCut + r
        val ringBottom = if (b.open) cy + Halo.TIPS * r + b.knobCut else cy + r + b.stroke / 2f
        if (packed || b.centred) {
            val stack = dH + (if (b.hasArrow) b.gapArrow * s + aH else 0f) + (if (b.hasWords) b.gapWords + b.wordsH else 0f)
            val digitsCy = cy - stack / 2f + dH / 2f
            val digitsBottom = digitsCy + dH / 2f
            val arrowCy = if (b.hasArrow) digitsBottom + b.gapArrow * s + aH / 2f else digitsBottom
            val above = if (b.hasArrow) arrowCy + aH / 2f else digitsBottom
            val wordsTop = if (b.hasWords) above + b.gapWords else above
            // a wide number's ink corners may clear the rim when the stack sits a little lower (or higher): the
            // smallest shift that fits, 0 when the centred stack fits or no shift does
            val d = slide(b, s, r, cy, digitsCy, arrowCy, wordsTop)
            val contentBottom = (if (b.hasWords) wordsTop + b.wordsH else above) + d
            return HaloForm(true, s, r, cy, max(ringBottom, contentBottom) + b.pad, digitsCy + d, 0f, arrowCy + d, wordsTop + d)
        }
        val digitsCy = cy + Halo.DIGITS_AT * r
        val digitsBottom = digitsCy + dH / 2f
        val arrowCy = if (b.hasArrow) max(cy + Halo.ARROW_AT * r, digitsBottom + b.gapArrow * s + aH / 2f) else digitsBottom
        val above = if (b.hasArrow) arrowCy + aH / 2f else digitsBottom
        val at = when {
            b.ring == HaloRing.FILLED -> Halo.DISC_WORD_AT
            b.hasArrow                -> Halo.WORD_AT
            else                      -> Halo.WORDS_AT
        }
        val wordsTop = if (b.hasWords) max(cy + at * r - b.wordsH / 2f, above + b.gapWords) else above
        val contentBottom = if (b.hasWords) wordsTop + b.wordsH else above
        return HaloForm(true, s, r, cy, max(ringBottom, contentBottom) + b.pad, digitsCy, 0f, arrowCy, wordsTop)
    }

    /**
     * How far a centred stack moves down (negative: up) so every part sits inside the circle of radius [r] around [cy]
     * (less the stroke and the inset): each part's corners allow a range of shifts, the stack takes the one nearest 0.
     * 0 when the centred stack fits, or when no shift does (the caller then grows the ring).
     */
    private fun slide(b: HaloBoxes, s: Float, r: Float, cy: Float, digitsCy: Float, arrowCy: Float, wordsTop: Float): Float {
        val limit = r - b.stroke / 2f - b.inset
        var lo = Float.NEGATIVE_INFINITY
        var hi = Float.POSITIVE_INFINITY
        fun part(half: Float, top: Float, bottom: Float) {
            if (half > limit) {
                lo = Float.POSITIVE_INFINITY
                return
            }
            val h = sqrt(limit * limit - half * half)
            lo = max(lo, -h - (top - cy))
            hi = min(hi, h - (bottom - cy))
        }
        val (inkHalf, inkTop, inkBottom) = b.ink(s, digitsCy)
        part(inkHalf, inkTop, inkBottom)
        if (b.hasArrow) part(b.arrowW * s / 2f, arrowCy - b.arrowH * s / 2f, arrowCy + b.arrowH * s / 2f)
        if (b.hasWords) part(b.wordsW / 2f, wordsTop, wordsTop + b.wordsH)
        return if (lo <= hi) 0f.coerceIn(lo, hi) else 0f
    }

    /** The bare number at scale [s]: digits on the axis, the arrow right of them, the words under the line */
    fun bare(b: HaloBoxes, s: Float): HaloForm {
        val line = max(b.digitsH, b.arrowH) * s
        val dx = b.digitsW * s / 2f + b.arrowGap * s + b.arrowW * s / 2f
        val wordsTop = if (b.hasWords) line + b.gapBare else line
        val height = if (b.hasWords) wordsTop + b.bareWordsH else line
        return HaloForm(false, s, 0f, 0f, height, line / 2f, dx, line / 2f, wordsTop)
    }

    /** The bare number as large as fits [available] (number scale from 1 down to the fit floor; the words keep their size) */
    private fun bareFit(b: HaloBoxes, available: Float): HaloForm {
        val line = max(b.digitsH, b.arrowH)
        val words = if (b.hasWords) b.gapBare + b.bareWordsH else 0f
        val s = if (line <= 0f) 1f else ((available - words) / line).coerceIn(CalmFit.HERO_FLOOR_SCALE, 1f)
        return bare(b, s)
    }

    /**
     * Whether everything in [f] sits inside its ring (an open ring: or inside its open bottom, below the tips): the
     * digits' ink box ([INK_CAP]), the arrow's box and the words' box
     */
    fun fits(b: HaloBoxes, f: HaloForm): Boolean {
        if (!f.ringed) return true
        val limit = f.r - b.stroke / 2f - b.inset
        fun ok(dx: Float, dy: Float) = hypot(dx, dy) <= limit + FIT_EPS || (b.open && dy > 0f && abs(dx) <= dy - b.inset * SQRT2)
        fun box(w: Float, h: Float, centreY: Float): Boolean {
            val top = centreY - h / 2f - f.cy
            val bottom = centreY + h / 2f - f.cy
            return ok(w / 2f, top) && ok(w / 2f, bottom)
        }
        val s = f.scale
        val (inkHalf, inkTop, inkBottom) = b.ink(s, f.digitsCy)
        return box(2f * inkHalf, inkBottom - inkTop, (inkTop + inkBottom) / 2f) &&
            (!b.hasArrow || box(b.arrowW * s, b.arrowH * s, f.arrowCy)) &&
            (!b.hasWords || box(b.wordsW, b.wordsH, f.wordsTop + b.wordsH / 2f))
    }

    /** The smallest radius from [lo] up (px steps) that holds everything at scale [s]; at most [HaloBoxes.maxR] */
    fun rNeed(b: HaloBoxes, s: Float, lo: Float, packed: Boolean = false): Float {
        var r = min(lo, b.maxR)
        while (r < b.maxR && !fits(b, ringForm(b, s, r, packed))) r += 1f
        return min(r, b.maxR)
    }

    /** The full form: the ring at its nominal radius (or as large as its words need), the number at full size */
    fun full(b: HaloBoxes): HaloForm = ringForm(b, 1f, rNeed(b, 1f, b.rNom))

    /**
     * A safety ring's tightest form at full size: the ring shrunk to [Halo.SHRINK] with everything at its place, or
     * number, arrow and words packed into one centred stack in the smallest ring that holds them, whichever is lower
     */
    private fun tight(b: HaloBoxes): HaloForm {
        val shrunk = ringForm(b, 1f, rNeed(b, 1f, b.rNom * b.shrink))
        val packed = ringForm(b, 1f, rNeed(b, 1f, b.rNom * b.shrink, packed = true), packed = true)
        return if (packed.height < shrunk.height) packed else shrunk
    }

    /**
     * The smallest form ([choose] at no room): the bare number at the fit floor for the open ring; the tight LOW or
     * URGENT LOW ring drawn at the floor as a whole; for the dashed ring the lower of the two.
     */
    fun floor(b: HaloBoxes): HaloForm {
        val s = CalmFit.HERO_FLOOR_SCALE
        return when (b.ring) {
            HaloRing.OPEN                   -> bare(b, s)
            HaloRing.CLOSED, HaloRing.FILLED -> tight(b).copy(whole = s)
            HaloRing.DASHED                 -> {
                val ring = tight(b).copy(whole = s)
                val bare = bare(b, s)
                if (bare.drawnHeight < ring.drawnHeight) bare else ring
            }
        }
    }

    /**
     * The min intrinsic height A reports to the middle. The middle's fit ([MiddleRules.split]) models a hero as a number
     * drawn from [CalmFit.HERO_MIN_SCALE] down to [CalmFit.HERO_FLOOR_SCALE] and infers its floor from min and max as
     * min − (max − min) · (MIN − FLOOR) / (1 − MIN). A reports the min under which that inferred floor is its real
     * smallest form ([floor]), so the middle never hands it less than it can draw, nor drops the curve's summary while A
     * could still make room. A dashed ring gives way only when even its floor ring does not fit, never so the full curve
     * fits: its min (where the middle parks a hero for the full curve) is at least that floor ring, which keeps the
     * inferred floor above the bare number's. Family's number reports min = max and is not affected.
     */
    fun reportedMin(b: HaloBoxes): Float {
        val q = (CalmFit.HERO_MIN_SCALE - CalmFit.HERO_FLOOR_SCALE) / (1f - CalmFit.HERO_MIN_SCALE)
        val top = full(b).height
        val model = (floor(b).drawnHeight + q * top) / (1f + q)
        val keep = if (b.ring == HaloRing.DASHED && b.keepDashed) tight(b).height * CalmFit.HERO_FLOOR_SCALE else 0f
        return min(top, max(model, keep))
    }

    /**
     * The largest form that fits [available] px (null = no limit), in the fit order of R2.5: the full ring; the ring
     * shrunk to [Halo.SHRINK]; then the open ring gives way to the bare number, whose number goes down to the fit floor
     * (its words keep their size, as Family's meta line). A safety ring stays: its stack packs at full size, then the
     * ring with everything in it is drawn smaller as a whole down to the floor, exactly as Family draws its LOW tile and
     * URGENT LOW block. Only a dashed ring that does not fit even at the floor gives way to the bare number, struck or
     * grey with its NO DATA / FROZEN? word and the last reading beside it, as Family draws stale (§7: still never fresh);
     * the LOW and URGENT LOW shapes never give way. Below the floor the floor form (the middle scrolls).
     */
    fun choose(b: HaloBoxes, available: Float?): HaloForm {
        val full = full(b)
        if (available == null || full.height <= available) return full
        val rLo = rNeed(b, 1f, b.rNom * b.shrink)
        var r = full.r
        while (r - 1f >= rLo) {
            r -= 1f
            val f = ringForm(b, 1f, r)
            if (f.height <= available) return f
        }
        if (b.ring == HaloRing.OPEN) return bareFit(b, available)
        val floor = CalmFit.HERO_FLOOR_SCALE
        val t = tight(b)
        if (t.height <= available) return t
        val whole = available / t.height
        if (whole < floor - EPS && b.ring == HaloRing.DASHED) {
            val bare = bareFit(b, available)
            if (bare.drawnHeight < t.height * floor) return bare
        }
        return t.copy(whole = whole.coerceIn(floor, 1f))
    }
}

// ---------------------------------------------------------------- the composable

/**
 * A's hero: the ring ([ring], from [Halo.ring]) around the number, the arrow under it and the words under the arrow, all
 * inside the ring. [compact]: an URGENT banner shows (the number at 56 dp). [onDigitsPlaced]: where the digits are, so
 * the backdrop's bloom is centred on them.
 */
@Composable
internal fun HaloHero(
    hero: Hero,
    meta: Meta,
    ring: HaloRing,
    compact: Boolean,
    light: CalmLight.Light,
    modifier: Modifier = Modifier,
    onDigitsPlaced: ((LayoutCoordinates) -> Unit)? = null,
    /** the design's hero slot ([CalmStyle.hero]) */
    type: HeroType = HeroType.FAMILY
) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val lit = light == CalmLight.Light.LIT
    // no data (30 min or older) says "– –", never its old value (review fix, §7: as Family, Glass and Orbit)
    val number = heroNumberText(hero, f)
    val size = heroSize(hero, compact, type)
    // the ring keeps the calm number's size in every form (a beaded ring is as big as the calm one: the identity stays)
    val base = if (compact) type.compact else type.size
    val weight = if (ring.form == HeroForm.LOW || ring.form == HeroForm.URGENT) type.alarmWeight else type.weight
    val arrowColor = heroArrowColor(c, hero, lit)
    val arrow = heroTrend(hero)
    val digitsColor = formDigitColor(c, ring.form, hero, light)
    // the tiny glow: only behind lit digits, never on the ring
    val glow = if (ring == HaloRing.OPEN && lit && c.glowAlpha > 0f) c.mint.copy(alpha = c.glowAlpha * Halo.GLOW_SHARE) else null
    val strike = heroStrike(c, hero)
    val digitsModifier = if (onDigitsPlaced != null) Modifier.onGloballyPositioned(onDigitsPlaced) else Modifier
    val look = HaloLook(
        ring = ring,
        knob = if (ring == HaloRing.OPEN) hero.glucoseMgdl?.let { Halo.angle(it) } else null,
        lit = lit && ring == HaloRing.OPEN,
        arc = Halo.arc(hero, lit && ring == HaloRing.OPEN),
        dot = Halo.knobDot(c, hero, lit && ring == HaloRing.OPEN),
        compact = compact
    )
    val share = if (ring == HaloRing.FILLED) Halo.DISC_SHARE else Halo.R_SHARE
    // review fix: LOW and URGENT LOW give way to the shared alarm form where the ring's digits would be smaller than Family's
    val alt = if (ring.form == HeroForm.LOW || ring.form == HeroForm.URGENT) heroSize(hero, compact) else null
    val policy = remember(ring, base, size, share, compact, alt) { HaloPolicy(ring, base * share, em = size, m = Halo.metrics(ring, compact), alt = alt) }
    Layout(
        contents = listOf<@Composable () -> Unit>(
            { HaloRingCanvas(look, Modifier.testTag(haloTag(ring))) },
            {
                // URGENT LOW: number and arrow on one line inside the disc
                if (ring == HaloRing.FILLED) Box(digitsModifier) { HeroLine(number, digitsColor, size, arrow, arrowColor, type = type, weight = weight) }
                else HeroDigits(number, digitsColor, size, strike, glow, digitsModifier, type = type, weight = weight)
            },
            { if (ring != HaloRing.FILLED && arrow != null) TrendArrowView(arrow, arrowColor, size * CalmType.ARROW_SHARE) },
            { HaloWords(meta, hero, onDisc = ring == HaloRing.FILLED) },
            { if (alt != null) SharedAlarmHero(hero, meta, compact, light) }
        ),
        modifier = modifier.fillMaxWidth(),
        measurePolicy = policy
    )
}

/** What the ring draws: its [ring] form, the knob's angle (null = none), the light, the value arc, the knob's dot */
@Immutable
internal data class HaloLook(val ring: HaloRing, val knob: Float?, val lit: Boolean, val arc: Halo.Arc, val dot: Color, val compact: Boolean = false)

/**
 * The words. Inside the ring one item per line, centred: the reading's age or "last reading 14:12", then the state word
 * or pill (nearest the ring's open bottom, as in A/SPEC S5; [wordFirst]: the word or pill first, as C's orbit stacks
 * number / arrow / word); in the URGENT LOW disc its inverted pill, then the age. Under the bare number (the ring gave
 * way) on one line when the width allows, the state word first, as Family's meta line ([HaloWordsPolicy]: the width
 * they are measured at decides).
 */
@Composable
internal fun HaloWords(
    meta: Meta, hero: Hero, onDisc: Boolean, wordFirst: Boolean = false,
    /**
     * Orbit's editorial captions: the age in tracked small caps (11 sp, +8 %); TalkBack reads the hero's caption. Stale,
     * no data and frozen keep the shared 13 sp line ("last reading 14:12", "1 min ago"), as in every design (review: an
     * old value's age is a safety cue, never drawn smaller)
     */
    caps: Boolean = false
) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val word = CalmQuiet.word(meta, hero)
    val age = CalmQuiet.age(meta)?.let { m -> stringResource(R.string.kusi_calm_age_minutes, m.toInt()) }
    val lastReading = if (metaIsStale(meta))
        meta.lastReadingAt?.let { stringResource(R.string.kusi_calm_last_reading, f.time(it)) } ?: stringResource(R.string.kusi_calm_no_reading)
    else null
    if (!onDisc && word == null && age == null && lastReading == null) return
    val capsNow = caps && lastReading == null && !hero.frozen
    val items = mutableListOf<@Composable () -> Unit>()
    // D/SPEC R2.2 #9: the URGENT LOW pill inverted inside the filled shape
    if (onDisc) items += { Pill(stateWordText(StateWord.URGENT_LOW), c.urgentInk, filled = true, ink = c.urgent) }
    if (wordFirst) word?.let { w -> items += { StateWordView(w) } }
    listOfNotNull(age, lastReading).forEach { t ->
        items += {
            if (capsNow && !onDisc) Text(
                t.uppercase(), color = c.text2, fontSize = CalmType.CAPTION, lineHeight = CalmType.BODY_LINE,
                fontWeight = FontWeight.Medium, letterSpacing = CAPS_TRACKING, maxLines = 1
            )
            else Text(
                t, color = if (onDisc) c.urgentInk else c.text2, fontSize = CalmType.BODY, lineHeight = CalmType.BODY_LINE,
                fontWeight = FontWeight.Medium, maxLines = 1
            )
        }
    }
    if (!wordFirst) word?.let { w -> items += { StateWordView(w) } }
    // on one line the state word leads, as in Family's meta line
    val inlineOrder = if (word != null && !onDisc && !wordFirst) listOf(items.lastIndex) + (0 until items.lastIndex) else items.indices.toList()
    val policy = remember(inlineOrder) { HaloWordsPolicy(Halo.WORD_LINE_GAP, Halo.WORD_ITEM_GAP, inlineOrder) }
    Layout(content = { items.forEach { item -> Box { item() } } }, modifier = Modifier.testTag(CalmTags.META), measurePolicy = policy)
}

/** Orbit's tracked small caps (+8 %) */
internal val CAPS_TRACKING = 0.08.em

/**
 * [HaloWords]' items stacked (one per line, centred, [lineGap] apart) or, when they fit the width they are measured at,
 * on one line ([itemGap] apart, in [inlineOrder], centred on the line). The ring measures them at their widest item, so
 * they stack; the bare number at its full width. No item wraps (single lines and pills).
 */
private class HaloWordsPolicy(private val lineGap: Dp, private val itemGap: Dp, private val inlineOrder: List<Int>) : MeasurePolicy {

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val ps = measurables.map { it.measure(Constraints(maxWidth = constraints.maxWidth)) }
        val gap = itemGap.roundToPx()
        val inlineW = ps.sumOf { it.width } + gap * (ps.size - 1).coerceAtLeast(0)
        val inline = ps.size > 1 && inlineW <= constraints.maxWidth
        val lineGapPx = lineGap.roundToPx()
        val w = if (inline) inlineW else ps.maxOfOrNull { it.width } ?: 0
        val h = if (inline) ps.maxOfOrNull { it.height } ?: 0 else ps.sumOf { it.height } + lineGapPx * (ps.size - 1).coerceAtLeast(0)
        val width = w.coerceIn(constraints.minWidth, max(constraints.minWidth, constraints.maxWidth))
        return layout(width, h.coerceAtLeast(constraints.minHeight)) {
            if (inline) {
                var x = (width - inlineW) / 2
                inlineOrder.forEach { k -> ps[k].place(x, (h - ps[k].height) / 2); x += ps[k].width + gap }
            } else {
                var y = 0
                ps.forEach { p -> p.place((width - p.width) / 2, y); y += p.height + lineGapPx }
            }
        }
    }

    private fun IntrinsicMeasureScope.inlineWidth(measurables: List<IntrinsicMeasurable>): Int =
        measurables.sumOf { it.maxIntrinsicWidth(Constraints.Infinity) } + itemGap.roundToPx() * (measurables.size - 1).coerceAtLeast(0)

    /** One line */
    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int = inlineWidth(measurables)

    /** Stacked: the widest item */
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int {
        val heights = measurables.map { it.maxIntrinsicHeight(Constraints.Infinity) }
        return if (measurables.size > 1 && inlineWidth(measurables) <= width) heights.maxOrNull() ?: 0
        else heights.sum() + lineGap.roundToPx() * (heights.size - 1).coerceAtLeast(0)
    }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        maxIntrinsicHeight(measurables, width)
}

/**
 * The ring itself, drawn in its box (radius = half the box less the knob's cut): the watch's ring ([HaloLook]). The
 * strokes, the gradient and the cuts are built once per size and look (review fix: not on every draw).
 */
@Composable
private fun HaloRingCanvas(look: HaloLook, modifier: Modifier) {
    val c = LocalCalmColors.current
    val draw = remember(look, c) {
        Modifier.drawWithCache {
            val cut = Halo.KNOB_CUT.toPx()
            val r = size.minDimension / 2f - cut
            val centre = Offset(size.width / 2f, size.height / 2f)
            val topLeft = Offset(centre.x - r, centre.y - r)
            val box = Size(2f * r, 2f * r)
            val w = (if (look.compact) Halo.TRACK_COMPACT else Halo.TRACK).toPx()
            val track = Stroke(w, cap = StrokeCap.Round)
            val butt = Stroke(w, cap = StrokeCap.Butt)
            val low = Stroke(Halo.LOW_STROKE.toPx())
            val urgentRing = Stroke(Halo.URGENT_RING.toPx())
            val discR = r - Halo.URGENT_RING.toPx() / 2f - Halo.URGENT_GAP.toPx()
            val lowReach = Halo.CUT_REACH * Halo.LOW_STROKE.toPx()
            val beads = Stroke(Halo.BEAD.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.01f, Halo.BEAD_STEP.toPx())))
            fun at(deg: Float, rr: Float = r): Offset {
                val rad = Math.toRadians(deg.toDouble())
                return Offset(centre.x + rr * cos(rad).toFloat(), centre.y + rr * sin(rad).toFloat())
            }
            val knobAt = look.knob?.let { at(it) }
            // the value arc: 7:30 to the knob; lit a sweep from the ring's blue to mint, else one solid tone
            val end = look.knob ?: Halo.START
            val arcBrush: Brush = when (look.arc) {
                Halo.Arc.LIT   -> haloSweep(HaloInk.arcFrom(c), HaloInk.arcTo(c), Halo.START, end, centre)
                Halo.Arc.GREY  -> SolidColor(HaloInk.arcGrey(c))
                Halo.Arc.AMBER -> SolidColor(c.amber)
            }
            val backdropAlpha = if (look.lit) HaloInk.backdropAlpha(c) else 0f
            val backdrop = if (backdropAlpha > 0f) Brush.radialGradient(
                0f to c.mint.copy(alpha = backdropAlpha), 0.6f to c.mint.copy(alpha = backdropAlpha * 0.55f), 1f to c.mint.copy(alpha = 0f),
                center = centre, radius = r + Halo.BACKDROP_REACH.toPx()
            ) else null
            val cutW = Halo.CUT.toPx()
            val reach = Halo.CUT_REACH * w
            onDrawBehind {
                if (r <= 0f) return@onDrawBehind
                when (look.ring) {
                    HaloRing.OPEN   -> {
                        backdrop?.let { drawCircle(it, r + Halo.BACKDROP_REACH.toPx(), centre) }
                        drawArc(HaloInk.track(c), Halo.START, Halo.SWEEP, false, topLeft, box, style = track)
                        drawArc(HaloInk.band(c), Halo.TARGET_FROM, Halo.TARGET_SWEEP, false, topLeft, box, style = butt)
                        if (look.knob != null && end > Halo.START) drawArc(arcBrush, Halo.START, end - Halo.START, false, topLeft, box, style = track)
                        // the watch's threshold cuts at 3,9 and 10, in the field's colour
                        listOf(Halo.TARGET_FROM, Halo.TARGET_FROM + Halo.TARGET_SWEEP).forEach { a -> drawLine(c.bg, at(a, r - reach), at(a, r + reach), cutW) }
                        knobAt?.let { p ->
                            drawCircle(c.bg, (Halo.KNOB_R + Halo.KNOB_RING).toPx(), p)
                            drawCircle(HaloInk.knob(c), Halo.KNOB_R.toPx(), p)
                            if (!c.dark) drawCircle(c.text.copy(alpha = 0.25f), Halo.KNOB_R.toPx() - 0.5.dp.toPx(), p, style = Stroke(1.dp.toPx()))
                            drawCircle(look.dot, Halo.KNOB_DOT.toPx(), p)
                        }
                    }

                    HaloRing.CLOSED -> {
                        drawCircle(c.red.copy(alpha = Halo.LOW_TINT), r, centre)
                        drawCircle(c.red, r, centre, style = low)
                        // the watch's threshold cuts at 3,9 and 10 stay on the closed track: Halo's low, not a plain circle
                        listOf(Halo.TARGET_FROM, Halo.TARGET_FROM + Halo.TARGET_SWEEP).forEach { a -> drawLine(c.bg, at(a, r - lowReach), at(a, r + lowReach), cutW) }
                    }

                    HaloRing.FILLED -> {
                        drawCircle(c.urgent.copy(alpha = Halo.DISC_ALPHA), discR, centre)
                        // the closed vermilion track around it, the field's gap between (the light palette: its red)
                        drawCircle(c.red, r, centre, style = urgentRing)
                    }

                    HaloRing.DASHED -> drawArc(HaloInk.bead(c), Halo.START, Halo.SWEEP, false, topLeft, box, style = beads)
                }
            }
        }
    }
    Spacer(modifier.then(draw))
}

/**
 * A sweep gradient from [from] at [startDeg] to [to] at [endDeg] (Compose degrees, clockwise from 3 o'clock), also when
 * the arc passes 3 o'clock (end beyond 360°)
 */
internal fun haloSweep(from: Color, to: Color, startDeg: Float, endDeg: Float, centre: Offset): Brush {
    if (endDeg <= startDeg) return SolidColor(from)
    if (endDeg <= 360f) return Brush.sweepGradient(0f to from, startDeg / 360f to from, endDeg / 360f to to, 1f to to, center = centre)
    val atZero = lerp(from, to, (360f - startDeg) / (endDeg - startDeg))
    return Brush.sweepGradient(0f to atZero, (endDeg - 360f) / 360f to to, startDeg / 360f to from, 1f to atZero, center = centre)
}

/**
 * Lays out ring, digits, arrow and words ([HaloGeometry]) in the height it is given: the hero group hands an adaptive
 * hero its room ([HeroGroup]), so the ring shrinks, packs, is drawn smaller as a whole or gives way here. Intrinsic
 * heights: max = the full ring, min = [HaloGeometry.reportedMin].
 *
 * [ring] is the fit policy (open gives way early, closed and filled never, dashed last); [m] the metrics. C's orbit
 * uses the same policy with its own metrics ([Orbit.metrics]: closed rim, the stack always centred).
 */
internal class HaloPolicy(
    private val ring: HaloRing,
    private val radius: Dp,
    /** the digits' font size (their ink is fitted, [HaloGeometry.INK_CAP]) */
    private val em: Dp,
    private val m: RingMetrics = Halo.metrics(ring),
    /**
     * A LOW or URGENT LOW ring's shared alarm form (the fifth content, [SharedAlarmHero]): Family's digit size for this
     * hero. Where the ring would draw its digits smaller than that, the shared form is drawn in its place (review fix:
     * the low's number never smaller than in Family, the banner's text as whole as in Family); null = none
     */
    private val alt: Dp? = null
) : MultiContentMeasurePolicy {

    private fun Density.boxes(width: Int, digitsW: Int, digitsH: Int, arrowW: Int, arrowH: Int, words: Words): HaloBoxes {
        val pad = m.pad.toPx()
        val knobCut = m.cut.toPx()
        return HaloBoxes(
            ring = ring,
            digitsW = digitsW.toFloat(), digitsH = digitsH.toFloat(),
            arrowW = arrowW.toFloat(), arrowH = arrowH.toFloat(),
            wordsW = words.stackedW.toFloat(), wordsH = words.stackedH.toFloat(),
            rNom = radius.toPx(),
            maxR = max(1f, width / 2f - pad - knobCut),
            inset = m.inset.toPx(), pad = pad, stroke = m.stroke.toPx(), knobCut = knobCut,
            gapArrow = m.gapArrow.toPx(), gapWords = m.gapWords.toPx(), gapBare = m.gapBare.toPx(), arrowGap = CalmSize.ARROW_GAP.toPx(),
            bareWordsH = words.bareH.toFloat(),
            openBottom = m.openBottom, centred = m.centred, keepDashed = m.keepDashed, shrink = m.shrink,
            digitsEm = if (digitsH > 0) em.toPx() else 0f
        )
    }

    private companion object {

        /** A ring whose digits are within half a pixel of Family's keeps its form */
        const val ALT_SLACK_PX = 0.5f
    }

    /** The words stacked (inside the ring: at their widest item) and under the bare number (at [width]: one line if it fits) */
    private class Words(val stackedW: Int, val stackedH: Int, val bareH: Int)

    private fun words(wordsM: List<IntrinsicMeasurable>, width: Int): Words {
        val stackedW = wordsM.maxOfOrNull { it.minIntrinsicWidth(Constraints.Infinity) } ?: 0
        return Words(stackedW, wordsM.sumOf { it.maxIntrinsicHeight(stackedW) }, wordsM.sumOf { it.maxIntrinsicHeight(width) })
    }

    override fun MeasureScope.measure(measurables: List<List<Measurable>>, constraints: Constraints): MeasureResult {
        val (ringM, digitsM, arrowM, wordsM) = measurables
        val w = if (constraints.hasBoundedWidth) constraints.maxWidth else (digitsM + wordsM).maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0
        val loose = Constraints(maxWidth = w)
        val digitsP = digitsM.map { it.measure(loose) }
        val arrowP = arrowM.map { it.measure(loose) }
        val words = words(wordsM, w)
        val b = boxes(w, digitsP.maxOfOrNull { it.width } ?: 0, digitsP.sumOf { it.height }, arrowP.maxOfOrNull { it.width } ?: 0, arrowP.sumOf { it.height }, words)
        val form = HaloGeometry.choose(b, if (constraints.hasBoundedHeight) constraints.maxHeight.toFloat() else null)
        val altM = measurables.getOrElse(4) { emptyList() }
        if (alt != null && altM.isNotEmpty() && (ring == HaloRing.CLOSED || ring == HaloRing.FILLED) &&
            em.toPx() * form.scale * form.whole < alt.toPx() - ALT_SLACK_PX
        ) {
            // the shared alarm form in the room the ring had (it scales its number as Family's hero group does)
            val altP = altM.map { it.measure(Constraints(maxWidth = w, maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else Constraints.Infinity)) }
            val altH = altP.maxOfOrNull { it.height } ?: 0
            return layout(w, altH.coerceAtLeast(constraints.minHeight)) { altP.forEach { it.place((w - it.width) / 2, 0) } }
        }
        // inside the ring the words stack (measured at their widest item); under the bare number they take the width
        val wordsP = wordsM.map { it.measure(Constraints(maxWidth = if (form.ringed) min(w, words.stackedW) else w)) }
        val d = if (form.ringed) (2f * (form.r + b.knobCut)).roundToInt() else 0
        val ringP = ringM.map { it.measure(Constraints.fixed(d, d)) }
        val h = ceil(form.drawnHeight).toInt().coerceAtLeast(constraints.minHeight)
        return layout(w, h) {
            val axis = w / 2f
            val k = form.whole
            // each part is placed with its centre where the form puts it, the whole form scaled by k around the top centre
            fun Placeable.at(cx: Float, cy: Float, scale: Float) {
                val x = axis + (cx - axis) * k
                val y = cy * k
                placeWithLayer((x - width / 2f).roundToInt(), (y - height / 2f).roundToInt()) {
                    scaleX = scale * k
                    scaleY = scale * k
                    transformOrigin = TransformOrigin.Center
                }
            }
            if (form.ringed) ringP.forEach { it.at(axis, form.cy, 1f) }
            digitsP.forEach { it.at(axis, form.digitsCy, form.scale) }
            arrowP.forEach { it.at(axis + form.arrowDx, form.arrowCy, form.scale) }
            var y = form.wordsTop
            wordsP.forEach { p ->
                p.at(axis, y + p.height / 2f, 1f)
                y += p.height
            }
        }
    }

    private fun IntrinsicMeasureScope.intrinsicBoxes(measurables: List<List<IntrinsicMeasurable>>, width: Int): HaloBoxes {
        val (_, digitsM, arrowM, wordsM) = measurables
        val dW = digitsM.maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0
        val aW = arrowM.maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0
        val wW = wordsM.maxOfOrNull { it.minIntrinsicWidth(Constraints.Infinity) } ?: 0
        // no width given: room for a ring of three times its nominal radius (the radius search stays bounded)
        val w = if (width == Constraints.Infinity) max(max(dW, wW), (radius.toPx() * 6f).roundToInt()) else width
        return boxes(w, dW, digitsM.sumOf { it.maxIntrinsicHeight(dW) }, aW, arrowM.sumOf { it.maxIntrinsicHeight(aW) }, words(wordsM, w))
    }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int =
        ceil(HaloGeometry.full(intrinsicBoxes(measurables, width)).height).toInt()

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<List<IntrinsicMeasurable>>, width: Int): Int =
        ceil(HaloGeometry.reportedMin(intrinsicBoxes(measurables, width))).toInt()

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int {
        val b = intrinsicBoxes(measurables, Constraints.Infinity)
        return (2f * (HaloGeometry.full(b).r + b.knobCut + b.pad)).roundToInt()
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<List<IntrinsicMeasurable>>, height: Int): Int =
        maxIntrinsicWidth(measurables, height)
}
