package app.aaps.kusi.calmhome.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaps.kusi.calmhome.model.CalmLight
import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.calmhome.model.Hero
import app.aaps.kusi.calmhome.model.HeroKind
import app.aaps.kusi.calmhome.model.Meta
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The orbit's forms in C "Orbit" (C/SPEC round 2): an alarm changes the orbit's **shape**, never its colour alone
 * (DESIGN_AND_PLAN §7), and a word always goes with it. The shape ladder is A's (open, closed, filled, dashed), made from
 * light: calm is an open arc of light, LOW closes it, URGENT LOW fills it, old glucose dashes it.
 */
enum class OrbitRim(internal val form: HeroForm) {

    /**
     * Calm (in range or above; the age from 6 min; a row such as loop not running): the bare rim, **open at the lower
     * right** where the light dies out. Where light catches the rim at 10:30 it gets its highlight, and the digits their
     * glow and corona, only while [CalmLight] says lit; unlit, the faint grey rim alone
     */
    OPEN(HeroForm.CALM),

    /** LOW: the rim closes into an even 2,5 dp vermilion ring with a faint red tint inside; red digits, the LOW pill */
    CLOSED(HeroForm.LOW),

    /** URGENT LOW: the orbit fills: a deep-red disc with a vermilion edge, the white number with its arrow beside it, the inverted URGENT LOW pill */
    FILLED(HeroForm.URGENT),

    /** Stale, no data or frozen: the closed rim dashed and grey; the grey number (struck when old), its word inside */
    DASHED(HeroForm.OLD),

    /** An URGENT banner owns the top over a calm number: the compact lens with the light off (the socket, no moon) */
    DARK(HeroForm.CALM)
}

/**
 * C "Orbit" (DISTINCT SPEC §7, the owner's Orbit watch face on the phone, `wear/.../orbit/OrbitWatchface.kt`): a glass
 * lens on deep space. A slightly lighter disc holds the number (84 dp, Light 300: editorial type), its arrow under it and
 * the words under the arrow in tracked small caps. The lens's rim is lit at 10:30 and dies out toward the lower right
 * (open from 3 to 6 o'clock), as on the watch's trackShader. One small accent sits on the rim at 10:30: the watch's lit
 * "moon" sphere while lit, its hollow socket unlit (fixed, never animated, no glow, no data: the same at 6,4 and 13,2).
 *
 * Material and light ([CalmLight]): the lens, the rim's base and the socket are drawn always, so Orbit stays itself when
 * unlit. Only while lit: the rim's highlight peaking at 10:30, the moon in place of the socket, the corona behind the
 * digits (the backdrop's small bloom) and the pale-mint digits with their glow.
 *
 * Abnormal states change the orbit's shape ([OrbitRim], [rim]): LOW closes the rim (an even vermilion ring), URGENT LOW
 * fills the lens, stale, no data and frozen close it dashed; under an URGENT banner the calm lens goes dark (compact,
 * the light off). HIGH and above range keep the open, unlit lens with amber digits at weight 500 and 400 (alarm digits
 * are never thin). The safety shapes (closed, filled, dashed) stay under a banner.
 *
 * Fit (measured, never a per-state flag): A's ring geometry ([HaloGeometry], [HaloPolicy]) with the orbit's metrics
 * ([metrics]: a closed rim, the stack always centred). The lens shrinks first; then the calm or dark lens gives way to
 * its compact form (number and arrow on one line, no lens, down to the fit floor); LOW and URGENT LOW never give way
 * (they pack and are drawn smaller as a whole); the dashed lens gives way only as the last step, and under an URGENT
 * banner before the curve's summary line would ([metrics]).
 *
 * Display only: the orbit is not a control (a tap on it is the hero's tap: Glance), nothing is sent.
 */
object Orbit {

    // ---- size, in shares of the number's base size (84 dp, 64 under an URGENT banner)

    /** The lens: R 106 around the 84 dp number */
    const val R_SHARE = 106f / 84f

    /** URGENT LOW: the lens fills, R 104 */
    const val DISC_SHARE = 104f / 84f

    /** The dark lens under a banner: R 82 around the 64 dp number */
    const val DARK_SHARE = 82f / 64f

    // ---- the light: Compose degrees, 0 = 3 o'clock, clockwise

    /** Where light catches the rim: 10:30 (the watch's TRACK_LIT corner, upper left); the moon or the socket sits here */
    const val LIGHT_AT = 225f

    /**
     * How far the base rim reaches from [LIGHT_AT] on each side before it has died out: 135°, so the rim is gone from
     * 3 o'clock to 6 o'clock (the open side, [GAP_FROM] … [GAP_TO]); a quarter of the circle, the lower right
     */
    const val REACH = 135f
    const val GAP_FROM = 0f
    const val GAP_TO = 90f

    /** The highlight: 160° → 290°, a 130° arc peaking at [LIGHT_AT] */
    const val HIGHLIGHT_FROM = 160f
    const val HIGHLIGHT_SWEEP = 130f

    /** The base rim's peak (at [LIGHT_AT]) and the highlight's peak: 34 % and 62 % by day, 20 % and 30 % at night */
    const val BASE_ALPHA = 0.34f
    const val BASE_ALPHA_NIGHT = 0.20f
    const val HIGHLIGHT_ALPHA = 0.62f
    const val HIGHLIGHT_ALPHA_NIGHT = 0.30f

    /** The dashed rim: the bead grey at 60 %; the URGENT LOW disc at night at 88 % (less red light at 03:00) */
    const val DASH_ALPHA = 0.60f
    const val DISC_ALPHA_NIGHT = 0.88f

    /** The rim's colours on the dark field; the light palette draws its ink instead ([rimInk]) */
    val RIM = Color(0xFFFFFFFF)
    val HIGHLIGHT = Color(0xFFFFFFFF)

    /** The digits' glow: 24 % against D's 30 %, only while lit */
    const val GLOW_SHARE = 0.24f / 0.30f

    /** The corona: a small bloom behind the digits (144 × 104 dp), drawn by the backdrop at the palette's bloom and only while lit */
    val CORONA_W: Dp = 144.dp
    val CORONA_H: Dp = 104.dp

    /** Deep space: a faint glow on the lens, radius 300 dp, by day ([Backdrops.SPACE]) */
    val SPACE_R: Dp = 300.dp
    val SPACE_GLOW = Color(0xFF0C1018)

    // ---- strokes (dp)
    val STROKE: Dp = 1.5.dp
    val HIGHLIGHT_STROKE: Dp = 2.6.dp
    val LOW_STROKE: Dp = 3.dp

    /** LOW: the red tint inside the closed rim */
    const val LOW_TINT = 0.06f
    val DISC_EDGE: Dp = 2.dp
    val DASH: Dp = 1.5.dp
    val DASH_ON: Dp = 3.dp
    val DASH_OFF: Dp = 5.dp

    /** The moon: an 11 dp sphere on the rim at 10:30 with a 2,5 dp cut of the field around it; the socket r 4,5, its rim 1 dp */
    val MOON: Dp = 11.dp
    val MOON_CUT: Dp = 2.5.dp
    val SOCKET: Dp = 4.5.dp

    // ---- space
    /** The drawing margin outside the radius: the moon with its cut and a hair */
    val CUT: Dp = 8.5.dp

    /** Around the orbit */
    val PAD: Dp = 8.dp

    /** Digits and words keep at least this far inside the rim's stroke */
    val INSET: Dp = 6.dp

    /** Number → arrow under it; arrow → words; the compact form's number → words */
    val GAP_ARROW: Dp = 6.dp
    val GAP_WORDS: Dp = 6.dp
    val GAP_BARE: Dp = 4.dp

    /** The arrow: a 30 dp box at the 84 dp number, a 2,2 dp stroke matched to the Light digits */
    const val ARROW_SHARE = 30f / 84f
    const val ARROW_STROKE_SHARE = 2.2f / 30f

    /**
     * The orbit for [hero]. [banner]: an URGENT banner owns the top, so the calm lens goes dark (the light off); the
     * safety shapes stay. Never null: every state has its orbit (it may still give way in the fit).
     */
    fun rim(hero: Hero, banner: Boolean): OrbitRim = when (hero.kind) {
        HeroKind.URGENT_BLOCK            -> OrbitRim.FILLED
        HeroKind.LOW_TILE                -> OrbitRim.CLOSED
        HeroKind.STALE, HeroKind.NO_DATA -> OrbitRim.DASHED
        HeroKind.NUMBER                  -> when {
            // re-panel 1603: a frozen value never looks fresh; no value = nothing current to show
            hero.frozen || hero.glucoseMgdl == null -> OrbitRim.DASHED
            banner                                  -> OrbitRim.DARK
            else                                    -> OrbitRim.OPEN
        }
    }

    /** The nominal radius's share of the number's base size */
    fun share(rim: OrbitRim): Float = when (rim) {
        OrbitRim.FILLED -> DISC_SHARE
        OrbitRim.DARK   -> DARK_SHARE
        else            -> R_SHARE
    }

    /**
     * The fit policy of [rim] ([HaloGeometry]): the calm and the dark lens give way to the compact form after they shrank,
     * LOW and URGENT LOW never, the dashed lens only as the last step
     */
    fun policy(rim: OrbitRim): HaloRing = when (rim) {
        OrbitRim.OPEN, OrbitRim.DARK -> HaloRing.OPEN
        OrbitRim.CLOSED              -> HaloRing.CLOSED
        OrbitRim.FILLED              -> HaloRing.FILLED
        OrbitRim.DASHED              -> HaloRing.DASHED
    }

    /**
     * The orbit's metrics: a closed rim (nothing may leave it, not even through the open side) and a centred stack.
     * [banner]: an URGENT banner owns the top, so the dashed lens gives way to the compact number before the curve's
     * summary line would; without one it is kept as A keeps its beads.
     */
    internal fun metrics(rim: OrbitRim, banner: Boolean = false): RingMetrics = RingMetrics(
        stroke = when (rim) {
            OrbitRim.OPEN, OrbitRim.DARK -> HIGHLIGHT_STROKE
            OrbitRim.CLOSED              -> LOW_STROKE
            OrbitRim.FILLED              -> DISC_EDGE
            OrbitRim.DASHED              -> DASH
        },
        pad = PAD, cut = CUT, inset = INSET, gapArrow = GAP_ARROW, gapWords = GAP_WORDS, gapBare = GAP_BARE,
        openBottom = false, centred = true, keepDashed = !banner
    )

    /** The digits' weight: Light while calm; above range 400, HIGH 500, LOW and URGENT LOW the alarm weight, old 400 */
    internal fun weight(rim: OrbitRim, hero: Hero, type: HeroType): FontWeight = when (rim.form) {
        HeroForm.LOW, HeroForm.URGENT -> type.alarmWeight
        HeroForm.OLD                  -> maxOf(type.weight, FontWeight.Normal)
        HeroForm.CALM                 -> when (hero.range) {
            GlucoseRange.HIGH  -> maxOf(type.weight, FontWeight.Medium)
            GlucoseRange.ABOVE -> maxOf(type.weight, FontWeight.Normal)
            else               -> type.weight
        }
    }

    /** The angle between [a] and [b], degrees, 0 … 180 */
    private fun between(a: Float, b: Float): Float {
        val d = abs(((a - b) % 360f + 360f) % 360f)
        return if (d > 180f) 360f - d else d
    }

    /** The base rim's share of its peak at [deg]: 1 at [LIGHT_AT], falling to 0 at [REACH] from it (the open side) */
    fun baseShare(deg: Float): Float = (1f - between(deg, LIGHT_AT) / REACH).coerceIn(0f, 1f)

    /** The highlight's share of its peak at [deg]: 1 at [LIGHT_AT], 0 at both ends of its arc and outside it */
    fun highlightShare(deg: Float): Float = (1f - between(deg, LIGHT_AT) / (HIGHLIGHT_SWEEP / 2f)).coerceIn(0f, 1f)

    /** Whether [deg] lies on the open side of the calm and the dark lens (the lower right, where no rim is drawn) */
    fun onOpenSide(deg: Float): Boolean {
        val d = ((deg % 360f) + 360f) % 360f
        return d > GAP_FROM && d < GAP_TO
    }

    /** The rim's ink: white on the dark field, the palette's ink on the light one */
    fun rimInk(c: CalmColors): Color = if (c.dark) RIM else c.text

    /** The base rim's peak for the palette */
    fun baseAlpha(c: CalmColors): Float = if (c.night) BASE_ALPHA_NIGHT else BASE_ALPHA

    /** The highlight's peak while lit (the light palette: its ink at the day's peak) */
    fun highlightAlpha(c: CalmColors): Float = if (c.night) HIGHLIGHT_ALPHA_NIGHT else HIGHLIGHT_ALPHA

    /** The sweep stops of a share function, every 15°, the colour [ink] at [peak] × the share */
    internal fun sweepStops(ink: Color, peak: Float, share: (Float) -> Float): Array<Pair<Float, Color>> =
        Array(SWEEP_STEPS + 1) { k ->
            val deg = k * 360f / SWEEP_STEPS
            deg / 360f to ink.copy(alpha = peak * share(deg))
        }

    /** 24 stops of 15°: the sweep's linear steps meet the shares' corners exactly */
    private const val SWEEP_STEPS = 24
}

/** Orbit's ink per palette (DISTINCT SPEC §7): material only, never a safety tone */
internal object OrbitInk {

    private fun pick(c: CalmColors, dark: Long, night: Long, light: Long) = Color(if (!c.dark) light else if (c.night) night else dark)

    /** The field: deep space, black at night, warm paper in the light palette */
    fun palette(c: CalmColors): CalmColors = c.copy(bg = pick(c, 0xFF05060A, 0xFF000000, 0xFFF6F5F1))

    /** The lens disc: centre, 75 % and edge (radial from 45 % / 40 %) */
    fun lens(c: CalmColors): List<Color> = listOf(
        pick(c, 0xFF141A26, 0xFF0F1219, 0xFFFFFFFF), pick(c, 0xFF0C0F17, 0xFF08090D, 0xFFF6F5F1), pick(c, 0xFF080A10, 0xFF040506, 0xFFF1EFE9)
    )

    /** The moon's sphere: highlight, mint, shadow (at night at 80 %) */
    fun moon(c: CalmColors): List<Color> {
        val k = if (c.night) 0.8f else 1f
        return listOf(pick(c, 0xFFE6FFF4, 0xFFE6FFF4, 0xFF7FD3AE), pick(c, 0xFF52DCA4, 0xFF52DCA4, 0xFF087F52), pick(c, 0xFF1E6B4F, 0xFF1E6B4F, 0xFF05553A)).map { it.copy(alpha = k) }
    }

    fun socketFill(c: CalmColors) = pick(c, 0xFF1A1F2A, 0xFF1A1F2A, 0xFFE6E4DE)
    fun socketRim(c: CalmColors) = pick(c, 0xFF8C95A8, 0xFF8C95A8, 0xFF9AA1AE)

    /** The dashed rim */
    fun dash(c: CalmColors) = Color(0xFF8A93A8).copy(alpha = Orbit.DASH_ALPHA)

    /** The hairline of the outline pills, the capsule and the chips (quieter), and of a locked button (quieter still) */
    fun outline(c: CalmColors, role: ControlRole, locked: Boolean = false): Color {
        val ink = if (c.dark) Color.White else c.text
        val a = when {
            locked                     -> 0.12f
            role == ControlRole.CHIP   -> 0.16f
            else                       -> 0.20f
        }
        return ink.copy(alpha = if (c.night) a * 0.7f else if (c.dark) a else a * 1.1f)
    }

    /** The sphere well: light, mid (45 %), dark */
    fun sphere(c: CalmColors): List<Color> = listOf(pick(c, 0xFF8A94A8, 0xFF6E7789, 0xFFFFFFFF), pick(c, 0xFF4A5366, 0xFF3B4352, 0xFFD9DCE2), pick(c, 0xFF262C38, 0xFF1E232D, 0xFFB6BCC7))
    fun sphereRim(c: CalmColors) = (if (c.dark) Color.White else c.text).copy(alpha = 0.18f)
    fun sphereGlyph(c: CalmColors) = if (c.dark) Color(0xFFE6EAF0) else c.text
}

/** The orbit's test tag, one per form */
internal fun orbitTag(rim: OrbitRim): String = "${CalmTags.ORBIT}_${rim.name.lowercase()}"

/**
 * C's hero: the lens ([rim], from [Orbit.rim]) around the number, the arrow under it and the words under the arrow (the
 * state word or pill first, then the reading's age or "last reading 14:12" in tracked caps), one centred stack; URGENT
 * LOW draws its arrow beside the number and its inverted pill under it. [compact]: an URGENT banner shows (the number at
 * 64 dp). [onDigitsPlaced]: where the digits are, so the backdrop's corona is centred on them.
 */
@Composable
internal fun OrbitHero(
    hero: Hero,
    meta: Meta,
    rim: OrbitRim,
    compact: Boolean,
    light: CalmLight.Light,
    modifier: Modifier = Modifier,
    onDigitsPlaced: ((LayoutCoordinates) -> Unit)? = null,
    /** the design's hero slot ([CalmStyle.hero]) */
    type: HeroType = HeroType.FAMILY
) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    // the light rule: only the calm lens is ever lit (lit = fresh, in range, nothing abnormal)
    val lit = light == CalmLight.Light.LIT && rim == OrbitRim.OPEN
    val number = heroNumberText(hero, f)
    val size = if (rim == OrbitRim.FILLED) type.urgent else heroSize(hero, compact, type)
    val base = if (compact) type.compact else type.size
    val weight = Orbit.weight(rim, hero, type)
    val arrowColor = heroArrowColor(c, hero, lit)
    // an old or missing value has no trend (as Family)
    val arrow = heroTrend(hero)
    // the dark lens's digits are never lit
    val digitsColor = formDigitColor(c, rim.form, hero, if (lit) CalmLight.Light.LIT else CalmLight.Light.UNLIT)
    // the tiny glow: only behind lit digits, never on the rim
    val glow = if (lit && c.glowAlpha > 0f) c.mint.copy(alpha = c.glowAlpha * Orbit.GLOW_SHARE) else null
    val strike = heroStrike(c, hero)
    val digitsModifier = if (onDigitsPlaced != null) Modifier.onGloballyPositioned(onDigitsPlaced) else Modifier
    val radius = base * Orbit.share(rim)
    // review fix: LOW and URGENT LOW give way to the shared alarm form where the lens's digits would be smaller than Family's
    val alt = if (rim.form == HeroForm.LOW || rim.form == HeroForm.URGENT) heroSize(hero, compact) else null
    val policy = remember(rim, radius, size, compact, alt) { HaloPolicy(Orbit.policy(rim), radius, em = size, m = Orbit.metrics(rim, banner = compact), alt = alt) }
    Layout(
        contents = listOf<@Composable () -> Unit>(
            { OrbitRimCanvas(rim, lit, Modifier.testTag(orbitTag(rim))) },
            {
                // URGENT LOW: number and arrow on one line inside the disc (the arrow and the pill do not both fit under it)
                if (rim == OrbitRim.FILLED) Box(digitsModifier) { HeroLine(number, digitsColor, size, arrow, arrowColor, type = type, weight = weight) }
                else HeroDigits(number, digitsColor, size, strike, glow, digitsModifier, type = type, weight = weight)
            },
            { if (rim != OrbitRim.FILLED && arrow != null) TrendArrowView(arrow, arrowColor, size * Orbit.ARROW_SHARE, strokeShare = Orbit.ARROW_STROKE_SHARE) },
            { HaloWords(meta, hero, onDisc = rim == OrbitRim.FILLED, wordFirst = true, caps = true) },
            { if (alt != null) SharedAlarmHero(hero, meta, compact, light) }
        ),
        modifier = modifier.fillMaxWidth(),
        measurePolicy = policy
    )
}

/**
 * The lens itself, drawn in its box (radius = half the box less [Orbit.CUT]). Gradients only, no blur, so it draws the
 * same on every GPU. [lit]: the highlight where light catches the rim and the moon (calm only); unlit the socket. The
 * brushes and strokes are built once per size and look (review fix: not on every draw).
 */
@Composable
private fun OrbitRimCanvas(rim: OrbitRim, lit: Boolean, modifier: Modifier) {
    val c = LocalCalmColors.current
    val draw = remember(rim, lit, c) {
        Modifier.drawWithCache {
            val r = size.minDimension / 2f - Orbit.CUT.toPx()
            val centre = Offset(size.width / 2f, size.height / 2f)
            val topLeft = Offset(centre.x - r, centre.y - r)
            val box = Size(2f * r, 2f * r)
            val stroke = Stroke(Orbit.STROKE.toPx())
            val butt = Stroke(Orbit.HIGHLIGHT_STROKE.toPx(), cap = StrokeCap.Butt)
            val low = Stroke(Orbit.LOW_STROKE.toPx())
            val edge = Stroke(Orbit.DISC_EDGE.toPx())
            val dash = Stroke(Orbit.DASH.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(Orbit.DASH_ON.toPx(), Orbit.DASH_OFF.toPx())))
            val lensStops = OrbitInk.lens(c)
            val lens = Brush.radialGradient(
                0f to lensStops[0], 0.75f to lensStops[1], 1f to lensStops[2],
                center = Offset(centre.x - 0.1f * r, centre.y - 0.2f * r), radius = r * 1.2f
            )
            // the base: brightest at 10:30, dying out toward the lower right, gone from 3 to 6 o'clock (open)
            val base = Brush.sweepGradient(*Orbit.sweepStops(Orbit.rimInk(c), Orbit.baseAlpha(c), Orbit::baseShare), center = centre)
            // the highlight where light catches the rim: only while lit, fading to 0 at both ends
            val highlight = if (lit) Brush.sweepGradient(*Orbit.sweepStops(if (c.dark) Orbit.HIGHLIGHT else c.text, Orbit.highlightAlpha(c), Orbit::highlightShare), center = centre) else null
            val accentAt = Math.toRadians(Orbit.LIGHT_AT.toDouble()).let { Offset(centre.x + r * cos(it).toFloat(), centre.y + r * sin(it).toFloat()) }
            val moonR = Orbit.MOON.toPx() / 2f
            val moonStops = OrbitInk.moon(c)
            val moon = Brush.radialGradient(0f to moonStops[0], 0.45f to moonStops[1], 1f to moonStops[2], center = Offset(accentAt.x - moonR * 0.35f, accentAt.y - moonR * 0.4f), radius = moonR * 1.4f)
            onDrawBehind {
                if (r <= 0f) return@onDrawBehind
                when (rim) {
                    OrbitRim.OPEN, OrbitRim.DARK -> {
                        drawCircle(lens, r, centre)
                        drawCircle(base, r, centre, style = stroke)
                        if (highlight != null) {
                            drawArc(highlight, Orbit.HIGHLIGHT_FROM, Orbit.HIGHLIGHT_SWEEP, false, topLeft, box, style = butt)
                            // the moon: the watch's lit disc, only while lit
                            drawCircle(c.bg, moonR + Orbit.MOON_CUT.toPx(), accentAt)
                            drawCircle(moon, moonR, accentAt)
                        } else {
                            // the empty socket (the watch's empty station): material, drawn unlit
                            drawCircle(c.bg, Orbit.SOCKET.toPx() + 2.dp.toPx(), accentAt)
                            drawCircle(OrbitInk.socketFill(c), Orbit.SOCKET.toPx(), accentAt)
                            drawCircle(OrbitInk.socketRim(c), Orbit.SOCKET.toPx() - 0.5.dp.toPx(), accentAt, style = Stroke(1.dp.toPx()))
                        }
                    }

                    OrbitRim.CLOSED              -> {
                        drawCircle(c.red.copy(alpha = Orbit.LOW_TINT), r, centre)
                        drawCircle(c.red, r, centre, style = low)
                    }

                    OrbitRim.FILLED              -> {
                        drawCircle(c.urgent.copy(alpha = if (c.night) Orbit.DISC_ALPHA_NIGHT else 1f), r, centre)
                        // the vermilion edge on the dark field (the light palette's urgent is the red itself, as Family's block)
                        if (c.dark) drawCircle(c.red, r, centre, style = edge)
                    }

                    OrbitRim.DASHED              -> {
                        drawCircle(lens, r, centre)
                        drawCircle(OrbitInk.dash(c), r, centre, style = dash)
                    }
                }
            }
        }
    }
    Spacer(modifier.then(draw))
}
