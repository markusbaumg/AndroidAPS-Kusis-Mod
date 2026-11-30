package app.aaps.kusi.calmhome.ui

import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaps.kusi.calmhome.model.CalmLight
import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.calmhome.model.Hero
import app.aaps.kusi.calmhome.model.HeroKind
import kotlin.math.abs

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

    /** URGENT LOW: the ring gives way to its compact form with Family's URGENT LOW block (spec check M1); the rim's filled disc stays for the form */
    FILLED(HeroForm.URGENT),

    /** Stale, no data or frozen: the closed rim dashed and grey; the grey number (struck when old), its word inside */
    DASHED(HeroForm.OLD),

    /** An URGENT banner owns the top over a calm number: the ring's compact form with the light off ([OrbitRing]) */
    DARK(HeroForm.CALM)
}

/**
 * C "Orbit" (DISTINCT SPEC §7, the owner's Orbit watch face on the phone, `wear/.../orbit/OrbitWatchface.kt`): the rim's
 * forms and light. Since build 1609 the ring with its satellites ([OrbitRing], [OrbitRingHero]) is Orbit's only hero:
 * the earlier lens with its moon and socket ([HaloPolicy] with the orbit's metrics) is gone (review 1609: unreachable).
 *
 * Material and light ([CalmLight]): the rim's base is drawn always, so Orbit stays itself when unlit. Only while lit:
 * the rim's highlight peaking at 10:30, the corona behind the digits (the backdrop's small bloom) and the pale-mint
 * digits with their glow.
 *
 * Abnormal states change the ring's shape ([OrbitRim], [rim]): LOW closes the rim (an even vermilion ring), stale, no
 * data and frozen close it dashed; URGENT LOW and an URGENT banner give the ring's compact form. HIGH and above range
 * keep the open, unlit rim with amber digits (alarm digits are never thinner than calm ones).
 *
 * Display only: the ring is not a control (a tap on the number is the hero's tap: Glance), nothing is sent.
 */
object Orbit {

    // ---- the light: Compose degrees, 0 = 3 o'clock, clockwise

    /** Where light catches the rim: 10:30 (the watch's TRACK_LIT corner, upper left) */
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

    // ---- space
    /** The rim's box reaches this far past its radius (the strokes and a margin; the ring's geometry decides the radius) */
    val CUT: Dp = 8.5.dp

    /**
     * The ring's form for [hero]. [banner]: an URGENT banner owns the top, so the calm ring goes dark (the light off, the
     * compact form); the safety shapes stay. Never null: every state has its form.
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

    /** The digits' weight: the design's calm weight; above range and HIGH at least 400 and 500, LOW and URGENT LOW the alarm weight, old at least 400 */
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

    /** Whether [deg] lies on the open side of the calm and the dark rim (the lower right, where no rim is drawn) */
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

    /** The lens inside the rim: centre, 75 % and edge (radial from 45 % / 40 %) */
    fun lens(c: CalmColors): List<Color> = listOf(
        pick(c, 0xFF141A26, 0xFF0F1219, 0xFFFFFFFF), pick(c, 0xFF0C0F17, 0xFF08090D, 0xFFF6F5F1), pick(c, 0xFF080A10, 0xFF040506, 0xFFF1EFE9)
    )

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
 * The rim with its lens, drawn in its box (radius = half the box less [Orbit.CUT]). Gradients only, no blur, so it draws
 * the same on every GPU. [lit]: the highlight where light catches the rim (calm only). The brushes and strokes are built
 * once per size and look (review fix: not on every draw).
 */
@Composable
internal fun OrbitRimCanvas(rim: OrbitRim, lit: Boolean, modifier: Modifier) {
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
            onDrawBehind {
                if (r <= 0f) return@onDrawBehind
                when (rim) {
                    OrbitRim.OPEN, OrbitRim.DARK -> {
                        drawCircle(lens, r, centre)
                        drawCircle(base, r, centre, style = stroke)
                        if (highlight != null) drawArc(highlight, Orbit.HIGHLIGHT_FROM, Orbit.HIGHLIGHT_SWEEP, false, topLeft, box, style = butt)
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
