package app.aaps.kusi.calmhome.ui

import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.aaps.kusi.calmhome.model.CalmLight
import app.aaps.kusi.calmhome.model.Hero
import app.aaps.kusi.calmhome.model.Meta

/**
 * The hero device: what surrounds the number and gives the screen its light (redesign 29 Nov 2026). The owner's answer
 * to "which design?" was "all, selectable": the setting "Design" ([app.aaps.kusi.calmhome.CalmHomeStringKey.Design],
 * stored as [value]) picks one, read live by the host, so a change shows without a restart. Every device keeps the
 * light rule ([CalmLight]) and every DESIGN_AND_PLAN §7 item; it only changes the frame and the backdrop.
 *
 * - [D_LIT], D "Family" (the default): the lit number on the black field. Pale-mint digits, the tiny glow, one soft
 *   bloom behind them and the Glass field's faint vignette by day; no ring, card or disc.
 * - [A_HALO], A "Halo" (A/SPEC round 2): a slim open ring as a quiet dial around the number, and a shape ladder for the
 *   alarms (LOW closes it, URGENT LOW fills it, stale or frozen dashes it; with an URGENT banner the calm ring steps
 *   aside). Drawn by [HaloHero], see [Halo].
 * - [B_CARD], B "Glass" (two glasses, 1 Dec 2026): the glucose glass holds the number, the curve glass under it the 3 h
 *   curve; the glucose glass's form follows the alarms (LOW darker with a red edge, URGENT LOW filled, a dashed edge when
 *   stale or frozen) and goes compact under an URGENT banner. Drawn by [GlassHero], see [GlassCard].
 * - [C_ORBIT], C "Orbit" (C/SPEC round 2): the number inside one bare orbit, lit where light catches the rim at 10:30
 *   (only while lit) and open at the lower right where the light dies out; the shape ladder for the alarms (LOW closes
 *   it, URGENT LOW fills it, stale or frozen dashes it; with an URGENT banner it goes dark). Drawn by [OrbitHero], see
 *   [Orbit].
 *
 * What the device owns: the backdrop ([heroBackdrop]: field, bloom, aurora) and the frame around the number (its own
 * hero, [DeviceHero], chosen once per state by [HeroFrame]). What every device shares and does not own: the light rule
 * ([CalmLight]), the digit colours ([heroDigitColor], [formDigitColor]), the number's text ([heroNumberText]), the glass
 * on the controls (B makes it quieter, [GlassCard.screenColors]). All four are built; a fifth would set [built] and fill
 * its branch in [HeroFrame.of], [DeviceHero] and [CalmStyles.of] (its slots, [CalmStyle]).
 */
enum class HeroDevice(val value: String, val built: Boolean) {
    D_LIT("family", built = true),
    A_HALO("halo", built = true),
    B_CARD("glass", built = true),
    C_ORBIT("orbit", built = true);

    companion object {

        /** The stored setting → the device; an unknown or empty value is the default (D) */
        fun of(value: String?): HeroDevice = entries.firstOrNull { it.value == value } ?: CalmHeroDevice.DEFAULT
    }
}

object CalmHeroDevice {

    /** The device without a stored choice (the setting's default): D "Family" */
    val DEFAULT: HeroDevice = HeroDevice.D_LIT

    /** What is drawn for [device]: the device itself once it is built, else D */
    fun drawn(device: HeroDevice): HeroDevice = if (device.built) device else HeroDevice.D_LIT
}

/**
 * What the drawn design does with a state (review fix: the choice in one place, so a fifth design is one branch here, one
 * in [DeviceHero] and one in [CalmStyles]). [ring], [pane], [orbit]: the form A, B or C draws; all null = the number as
 * Family draws it (Family, or a frame that steps aside: Halo's calm ring under an URGENT banner, a ring or an orbit that
 * gave way in the fit).
 */
@Immutable
internal data class HeroFrame(val device: HeroDevice, val ring: HaloRing? = null, val pane: GlassPane? = null, val orbit: OrbitRim? = null) {

    /** The design draws its own hero with the words inside its frame: no meta line under it */
    val ownsWords: Boolean get() = ring != null || pane != null || orbit != null

    /** A and C report where their digits are (above the frame's centre) for the backdrop; the rest is centred in the hero group */
    val reportsDigits: Boolean get() = ring != null || orbit != null

    /**
     * A calm frame (decoration, it gives way first) yields to the URGENT banner's AAPS text: the middle hands it the room
     * less what the text still lacks ([CalmMiddle] heroYields). C's dark orbit and B's calm or grey number zone (the card
     * stays under a banner, distinct designs) are the calm forms that stay under a banner (spec check 11: the banner's text
     * comes first). Halo's and Orbit's LOW and URGENT LOW yield too, through the shared alarm form ([sharedAlarm]); Glass's
     * LOW tile, Halo's beads and Orbit's dashed rim never yield; Family's number keeps the split.
     */
    val yieldsToBanner: Boolean get() = (ring?.form ?: orbit?.form) == HeroForm.CALM || pane == GlassPane.CALM || pane == GlassPane.STALE || sharedAlarm

    /**
     * Review fix (banner text, LOW digits): Halo's closed or filled ring and Orbit's closed or filled lens may give way to
     * the shared alarm form ([SharedAlarmHero], Family's LOW tile or URGENT LOW block) where the ring would draw its digits
     * smaller than Family's; such a frame also yields to the URGENT banner's AAPS text, so the banner says as much as in
     * Family. Where there is room the ring stays.
     */
    val sharedAlarm: Boolean get() = (ring?.form ?: orbit?.form).let { it == HeroForm.LOW || it == HeroForm.URGENT }

    companion object {

        /** The frame [device] draws for [hero]; [banner]: an URGENT banner shows */
        fun of(device: HeroDevice, hero: Hero, banner: Boolean): HeroFrame = when (val d = CalmHeroDevice.drawn(device)) {
            HeroDevice.D_LIT   -> HeroFrame(d)
            HeroDevice.A_HALO  -> HeroFrame(d, ring = Halo.ring(hero, banner))
            HeroDevice.B_CARD  -> HeroFrame(d, pane = GlassCard.pane(hero))
            HeroDevice.C_ORBIT -> HeroFrame(d, orbit = Orbit.rim(hero, banner))
        }
    }
}

/**
 * The hero [frame] draws: A's ring ([HaloHero]), B's pane ([GlassHero]), else the number as Family draws it
 * ([HeroView]). C "Orbit" draws its ring with the satellites ([OrbitRingHero], [ReadGroup.Ring]) and never comes here. [compact]: an URGENT banner shows. [onDigitsPlaced]: where A's and C's digits are, so the
 * backdrop is centred on them ([HeroFrame.reportsDigits]).
 */
@Composable
internal fun DeviceHero(
    frame: HeroFrame, hero: Hero, meta: Meta, compact: Boolean, light: CalmLight.Light, onDigitsPlaced: (LayoutCoordinates) -> Unit,
    /** the design's hero slot ([CalmStyle.hero]) */
    type: HeroType = HeroType.FAMILY,
    /** Glass: the loop line follows in the glucose glass (its zone's bottom pad is smaller); the others ignore it */
    line: Boolean = false
) {
    when {
        frame.ring != null  -> HaloHero(hero, meta, frame.ring, compact = compact, light = light, onDigitsPlaced = onDigitsPlaced, type = type)
        frame.pane != null  -> GlassHero(hero, meta, frame.pane, compact = compact, light = light, type = type, line = line)
        else                -> HeroView(hero, compact = compact, light = light, type = type)
    }
}

/** The in-range digits: lit → the palette's lit digits (pale mint), unlit → neutral. Out of range the caller decides. */
internal fun heroDigitColor(c: CalmColors, light: CalmLight.Light): Color = if (light == CalmLight.Light.LIT) c.litDigits else c.text

/**
 * The colours and the light the backdrop draws with (only these: a state tick or a palette fade that changes nothing
 * here keeps the cached paints)
 */
@Immutable
internal data class BackdropLook(
    val fieldCentre: Color?, val fieldMid: Color?, val mint: Color, val bloomAlpha: Float, val light: CalmLight.Light,
    val dark: Boolean = true, val night: Boolean = false
) {

    companion object {

        fun of(c: CalmColors, light: CalmLight.Light) = BackdropLook(c.fieldCentre, c.fieldMid, c.mint, c.bloomAlpha, light, c.dark, c.night)
    }
}

/**
 * The design's backdrop ([CalmStyle.background]), drawn behind the whole screen (so neither the middle's scroll nor the
 * hero's touch clip cuts it) and centred on the digits ([centre], in the screen's coordinates; unspecified = not laid out
 * yet, read in the draw phase only). The field is drawn always (the design stays itself when unlit), the light only
 * while [BackdropLook.light] is lit: the skeleton decides that, not the layer. Dithered against OLED banding, never
 * animated.
 *
 * The caller remembers the modifier per backdrop and [look] (review fix: a new lambda on every recomposition would
 * rebuild the paints on each state tick); the paints are built once per look and size.
 */
internal fun Modifier.heroBackdrop(backdrop: Backdrop, look: BackdropLook, centre: State<Offset>): Modifier =
    drawWithCache {
        val paints = backdrop.field.paints(this, look) + if (look.light == CalmLight.Light.LIT) backdrop.light.paints(this, look) else emptyList()
        onDrawBehind {
            val at = centre.value
            // a layer at a fixed place on the screen (Glass's aurora) draws at once; one on the digits once they are placed
            paints.forEach { e -> (e.at ?: at.takeIf { it.isSpecified })?.let { drawEllipse(e, it) } }
        }
    }

/**
 * One soft ellipse: radii [rx] × [ry] px, a radial [paint] centred at 0,0 with radius [rx]; drawn at [at] (the screen's
 * coordinates), null = on the digits
 */
internal class Ellipse(val rx: Float, val ry: Float, val paint: Paint, val at: Offset? = null)

/** The backdrop layers the designs are made of ([CalmStyles]) */
internal object Backdrops {

    /** The Glass field by day: a faint vignette centred on the number ([CalmColors.fieldCentre]); none at night or in light */
    val VIGNETTE = BackdropLayer { scope, look ->
        val centre = look.fieldCentre
        val mid = look.fieldMid
        if (centre == null || mid == null) emptyList()
        else {
            val rx = with(scope) { HeroLight.FIELD_W.toPx() }
            listOf(Ellipse(rx, with(scope) { HeroLight.FIELD_H.toPx() }, radial(rx, intArrayOf(centre.toArgb(), mid.toArgb(), mid.copy(alpha = 0f).toArgb()), HeroLight.FIELD_STOPS)))
        }
    }

    /**
     * The bloom behind the lit number: one soft ellipse of mint, [w] × [h] (D's 252 × 180 dp; C's corona smaller), at
     * [share] of the palette's [BackdropLook.bloomAlpha] (A: the widget's 7 % against D's 11 %)
     */
    fun bloom(share: Float = 1f, w: Dp = HeroLight.BLOOM_W, h: Dp = HeroLight.BLOOM_H) = BackdropLayer { scope, look ->
        val alpha = look.bloomAlpha * share
        if (alpha <= 0f) emptyList()
        else {
            // closest-side of the w × h box
            val rx = with(scope) { w.toPx() } / 2f
            val colors = IntArray(HeroLight.BLOOM_SHARES.size) { k -> look.mint.copy(alpha = alpha * HeroLight.BLOOM_SHARES[k]).toArgb() }
            listOf(Ellipse(rx, with(scope) { h.toPx() } / 2f, radial(rx, colors, HeroLight.BLOOM_STOPS)))
        }
    }

    /** Nothing: Halo's pure black field (its only glow is the ring's backdrop, drawn by the ring while lit) */
    val NONE = BackdropLayer { _, _ -> emptyList() }

    /**
     * B "Glass": the aurora, material (always, in every state, it never takes a state hue): the owner's wallpaper teal
     * top left, indigo right, blue bottom left ([GlassCard.AURORA_LAYERS]); dimmed at night ([GlassCard.AURORA_NIGHT])
     */
    val AURORA = BackdropLayer { scope, look ->
        val w = scope.size.width
        val h = scope.size.height
        GlassCard.AURORA_LAYERS.mapNotNull { a ->
            val (color, alpha) = a.tone(look)
            if (alpha <= 0f) null
            else {
                val rx = w * a.rx
                val colors = intArrayOf(color.copy(alpha = alpha).toArgb(), color.copy(alpha = alpha * 0.55f).toArgb(), color.copy(alpha = 0f).toArgb())
                Ellipse(rx, h * a.ry, radial(rx, colors, floatArrayOf(0f, 0.45f, 1f)), at = Offset(w * a.cx, h * a.cy))
            }
        }
    }

    /** C "Orbit": deep space, a faint radial glow on the lens (by day, dark only; [Orbit.SPACE_GLOW]) */
    val SPACE = BackdropLayer { scope, look ->
        if (!look.dark || look.night) emptyList()
        else {
            val rx = with(scope) { Orbit.SPACE_R.toPx() }
            val g = Orbit.SPACE_GLOW
            listOf(Ellipse(rx, rx, radial(rx, intArrayOf(g.toArgb(), g.copy(alpha = 0.5f).toArgb(), g.copy(alpha = 0f).toArgb()), floatArrayOf(0f, 0.5f, 1f))))
        }
    }
}

internal fun radial(radius: Float, colors: IntArray, stops: FloatArray): Paint = Paint().apply {
    isAntiAlias = true
    // OLED banding: a gradient this faint shows steps without dithering (D/SPEC R2.6)
    isDither = true
    shader = RadialGradient(0f, 0f, radius, colors, stops, Shader.TileMode.CLAMP)
}

private fun DrawScope.drawEllipse(e: Ellipse, at: Offset) {
    drawIntoCanvas { canvas ->
        val nc = canvas.nativeCanvas
        nc.save()
        nc.translate(at.x, at.y)
        nc.scale(1f, e.ry / e.rx)
        nc.drawCircle(0f, 0f, e.rx, e.paint)
        nc.restore()
    }
}

/**
 * The shared alarm form (review fix): Halo's and Orbit's LOW and URGENT LOW where their ring would draw the digits smaller
 * than Family's ([HaloPolicy] decides, measured): exactly Family's hero group, the LOW tile or the URGENT LOW block with
 * the meta line under it, at Family's sizes. So in a tight frame (an URGENT banner over a low, German at font 1,3) every
 * design shows the low the same way, with the banner's text as whole as in Family.
 */
@Composable
internal fun SharedAlarmHero(hero: Hero, meta: Meta, compact: Boolean, light: CalmLight.Light) {
    HeroGroup(
        number = { HeroView(hero, compact = compact, light = light) },
        meta = { MetaLine(meta, hero = hero) },
        gap = if (metaShown(meta, hero)) 4.dp else 0.dp,
        modifier = Modifier.fillMaxWidth().testTag(CalmTags.SHARED_ALARM)
    )
}
