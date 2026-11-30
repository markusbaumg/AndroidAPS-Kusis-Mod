package app.aaps.kusi.calmhome.ui

import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.calmhome.model.BasalNow
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.CalmLight
import app.aaps.kusi.calmhome.model.CalmStateMapper
import app.aaps.kusi.calmhome.model.TempBasalNow
import androidx.compose.ui.graphics.Color
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import java.util.Locale

/**
 * Orbit's four satellites (SPEC §3, spec check M3, M6, M12): what each disc shows per state, from the mapped state only.
 * Pure: [OrbitDiscs.of] and the disc colours ([DiscInkSet]).
 */
class OrbitDiscsTest {

    private val en = Locale.ENGLISH
    private val f = CalmFormat(en) { "14:00" }
    private val screens = ShipFixtures.screens(en).associateBy { it.name }
    private fun input(name: String): CalmInput = screens[name]?.input ?: CalmFixtures.all(en).first { it.name == name }.input

    private fun discs(i: CalmInput): Map<DiscStation, DiscContent> {
        val s = CalmStateMapper.map(i)
        return OrbitDiscs.of(s.facts, s.basalNow, s.hero, CalmLight.of(s), banner = s.banner != null, mmol = s.hero.mmol, f = f).associateBy { it.station }
    }

    @Test
    fun `the four stations in TalkBack's order, at the watch's clock positions`() {
        val d = OrbitDiscs.of(
            CalmStateMapper.map(input("01_in_range")).facts, BasalNow.Profile(0.85), CalmStateMapper.map(input("01_in_range")).hero,
            CalmLight.Light.LIT, banner = false, mmol = true, f = f
        )
        assertThat(d.map { it.station }).containsExactly(DiscStation.COB, DiscStation.BASAL, DiscStation.IOB, DiscStation.TARGET).inOrder()
        // COB upper left, BASAL upper right, IOB lower left (over Insulin), TARGET lower right (over Target)
        assertThat(DiscStation.entries.map { it.clock }).containsExactly(330f, 30f, 210f, 150f).inOrder()
    }

    @Test
    fun `lit - in range and fresh, IOB, BASAL lit in their hues, COB 0 and the profile target quiet`() {
        val d = discs(input("01_in_range"))
        assertThat(d.getValue(DiscStation.IOB).let { Triple(it.value, it.look, it.hue) }).isEqualTo(Triple("1,25", DiscLook.LIT, DiscHue.IOB))
        assertThat(d.getValue(DiscStation.BASAL).let { Triple(it.value, it.look, it.hue) }).isEqualTo(Triple("0,85", DiscLook.LIT, DiscHue.BASAL))
        // "0 COB" always shown, quiet (review nice-to-have)
        assertThat(d.getValue(DiscStation.COB).let { Triple(it.value, it.look, it.ink) }).isEqualTo(Triple("0", DiscLook.QUIET, DiscInk.TEXT2))
        assertThat(d.getValue(DiscStation.TARGET).let { Triple(it.value, it.look, it.hue) }).isEqualTo(Triple("5,5", DiscLook.QUIET, DiscHue.SLATE))
        assertThat(d.getValue(DiscStation.TARGET).tt).isNull()
        assertThat(d.values.all { it.known }).isTrue()
    }

    @Test
    fun `unlit - out of range or aged, the discs keep their values but lose their light`() {
        val d = discs(input("02_high_rising"))
        assertThat(d.getValue(DiscStation.IOB).look).isEqualTo(DiscLook.UNLIT)
        assertThat(d.getValue(DiscStation.BASAL).look).isEqualTo(DiscLook.UNLIT)
        assertThat(d.getValue(DiscStation.IOB).ink).isEqualTo(DiscInk.VALUE)
        // 8 min old, in range: the light goes out with the age line (CalmLight), the values stay
        val aged = discs(input("01_in_range").let { it.copy(bgTimestamp = it.now - 8 * 60_000L) })
        assertThat(aged.getValue(DiscStation.IOB).let { it.look to it.value }).isEqualTo(DiscLook.UNLIT to "1,25")
    }

    @Test
    fun `stale and no data - the discs keep their values, unlit, never a safety tone`() {
        listOf("04_no_glucose_20min").forEach { n ->
            val d = discs(input(n))
            assertWithMessage(n).that(d.values.map { it.look }.toSet()).containsNoneOf(DiscLook.LIT, DiscLook.WELL)
            assertWithMessage(n).that(d.getValue(DiscStation.IOB).known).isTrue()
        }
        val none = discs(input("01_in_range").copy(bgMgdl = null, bgTimestamp = null, trend = null, deltaMgdl = null))
        assertThat(none.values.map { it.look }.toSet()).containsNoneOf(DiscLook.LIT, DiscLook.WELL)
    }

    @Test
    fun `LOW and URGENT LOW - every disc a well, its value in text, the TT kept in purple`() {
        listOf("03b_low_carbs_required", "03_urgent_low_night").forEach { n ->
            val d = discs(input(n))
            assertWithMessage(n).that(d.values.filter { it.known }.map { it.look }.toSet()).containsExactly(DiscLook.WELL)
            assertWithMessage(n).that(d.getValue(DiscStation.IOB).ink).isEqualTo(DiscInk.TEXT)
        }
        val lowTt = discs(input("03b_low_carbs_required").copy(tt = input("07b_target_running").tt))
        assertThat(lowTt.getValue(DiscStation.TARGET).let { Triple(it.look, it.hue, it.ink) }).isEqualTo(Triple(DiscLook.WELL, DiscHue.TT, DiscInk.PURPLE))
    }

    @Test
    fun `a TT running - violet with caption TT, a range as two ends, an ended TT goes back to the profile target`() {
        val running = input("07b_target_running")
        val d = discs(running).getValue(DiscStation.TARGET)
        assertThat(d.hue).isEqualTo(DiscHue.TT)
        assertThat(d.tt).isNotNull()
        assertThat(d.range).isNull()
        assertThat(d.ink).isNotEqualTo(DiscInk.TEXT3)
        // a range TT 7,8–8,3
        val range = running.copy(tt = running.tt!!.copy(lowMgdl = 7.8 * 18.0182, highMgdl = 8.3 * 18.0182))
        val r = discs(range).getValue(DiscStation.TARGET)
        assertThat(r.value).isEqualTo("7,8–8,3")
        assertThat(r.range).isEqualTo("7,8" to "8,3")
        // ended: the TT's end has passed, the disc shows the profile target again (quiet slate, no caption TT)
        val tt = checkNotNull(running.tt)
        val ended = discs(running.copy(now = tt.start + tt.duration + 60_000L, tt = tt, targetActive = false)).getValue(DiscStation.TARGET)
        assertThat(ended.tt).isNull()
        assertThat(ended.hue).isEqualTo(DiscHue.SLATE)
    }

    @Test
    fun `not known - IOB, COB, target and basal show a dash, never 0 (M6)`() {
        val start = discs(input("01_in_range").copy(iobKnown = false, cobKnown = false))
        listOf(DiscStation.IOB, DiscStation.COB).forEach { s ->
            assertWithMessage("$s").that(start.getValue(s).let { Triple(it.value, it.look, it.ink) }).isEqualTo(Triple("–", DiscLook.UNKNOWN, DiscInk.TEXT3))
            assertWithMessage("$s").that(start.getValue(s).known).isFalse()
        }
        val cobNull = discs(input("01_in_range").copy(cob = null))
        assertThat(cobNull.getValue(DiscStation.COB).value).isEqualTo("–")
        // no profile: no target, no profile basal
        val noProfile = discs(input("01_in_range").copy(target = "", profileBasal = null, profileText = null, profileTargetMgdl = null))
        assertThat(noProfile.getValue(DiscStation.TARGET).value).isEqualTo("–")
        assertThat(noProfile.getValue(DiscStation.BASAL).value).isEqualTo("–")
        // the pump not initialized, no APS
        assertThat(discs(input("01_in_range").copy(pumpInitialized = false)).getValue(DiscStation.BASAL).value).isEqualTo("–")
        // never "0" for a value AAPS does not know: only a stopped pump or a zero temp
        assertThat(OrbitDiscs.UNKNOWN).isNotEqualTo("0")
    }

    @Test
    fun `BASAL - the pump line's order, a stopped pump's 0 in text, a zero temp 0, a temp its rate`() {
        val fault = discs(input("05_pod_fault")).getValue(DiscStation.BASAL)
        assertThat(fault.value).isEqualTo("0")
        assertThat(fault.ink).isEqualTo(DiscInk.TEXT)
        val zero = discs(input("01_in_range").copy(tempBasal = TempBasalNow(0.0, null))).getValue(DiscStation.BASAL)
        assertThat(zero.value).isEqualTo("0")
        assertThat(zero.known).isTrue()
        assertThat(discs(input("01_in_range").copy(tempBasal = TempBasalNow(1.4, null))).getValue(DiscStation.BASAL).value).isEqualTo("1,40")
        // a negative IOB keeps its sign
        val neg = discs(input("01_in_range").copy(iob = -1.25)).getValue(DiscStation.IOB)
        assertThat(neg.value.drop(1)).isEqualTo("1,25")
        assertThat(neg.value.first()).isAnyOf('-', '\u2212')
        assertThat(neg.look).isEqualTo(DiscLook.LIT)
    }

    @Test
    fun `COB - under 5 g quiet, from 5 g lit in its hue`() {
        assertThat(discs(input("01_in_range").copy(cob = 3.0)).getValue(DiscStation.COB).look).isEqualTo(DiscLook.QUIET)
        val c = discs(input("01_in_range").copy(cob = 24.0)).getValue(DiscStation.COB)
        assertThat(Triple(c.value, c.look, c.hue)).isEqualTo(Triple("24", DiscLook.LIT, DiscHue.COB))
    }

    /** M12: no disc ever takes a safety tone (red, amber, urgent, mint), in any palette, any look, any ink */
    @Test
    fun `no safety tone on any disc, in the dark, night and light palettes (M12)`() {
        val palettes = listOf(CalmPalette.Dark, CalmPalette.Night, CalmPalette.Light).flatMap { listOf(it, CalmStyles.ORBIT.colorsFor(it)) }
        palettes.forEach { c ->
            val safety = setOf(c.red, c.amber, c.urgent, c.urgentInk, c.redSoft, c.amberSoft, c.mint, c.lowTint).map { it.copy(alpha = 1f) }.toSet()
            fun clean(what: String, col: Color) = assertWithMessage("$what (night ${c.night}, dark ${c.dark})").that(col.copy(alpha = 1f)).isNotIn(safety)
            DiscInk.entries.forEach { clean("value $it", DiscInkSet.value(it, c)) }
            DiscLook.entries.forEach { look ->
                clean("caption $look", DiscInkSet.caption(look, c))
                DiscHue.entries.forEach { hue ->
                    clean("rim $look $hue", DiscInkSet.rim(look, hue, c))
                    clean("body $look $hue", DiscInkSet.body(look, hue).first)
                }
            }
        }
        // and the hues themselves are none of the tones
        DiscHue.entries.forEach { h -> assertThat(listOf(h.rim, h.body)).containsNoneOf(CalmPalette.Dark.red, CalmPalette.Dark.amber, CalmPalette.Dark.urgent, CalmPalette.Dark.mint) }
    }

    @Test
    fun `the discs read the state only - an alarm banner makes no disc red, the TT stays violet`() {
        val s = CalmStateMapper.map(input("05e_pump_not_reached").copy(tt = input("07b_target_running").tt))
        val d = OrbitDiscs.of(s.facts, s.basalNow, s.hero, CalmLight.of(s), banner = true, mmol = true, f = f)
        assertThat(d.map { it.look }).doesNotContain(DiscLook.WELL)
        assertThat(d.last().hue).isEqualTo(DiscHue.TT)
        // pod not reached: the temp basal the pod runs (1,40 until 14:46), as the banner says
        assertThat(d[1].value).isEqualTo("1,40")
        assertThat(input("05e_pump_not_reached").trend).isNotEqualTo(TrendArrow.DOUBLE_DOWN)
    }
}
