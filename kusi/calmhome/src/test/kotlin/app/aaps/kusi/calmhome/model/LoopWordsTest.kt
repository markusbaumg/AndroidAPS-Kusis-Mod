package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.kusi.widget.WidgetLogic.BasalState
import app.aaps.kusi.widget.WidgetLogic.Freshness
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Every running mode → one glyph, one word, one line or row (design §4.4). */
class LoopWordsTest {

    private val now = 1_800_000_000_000L

    private fun input(
        mode: RM.Mode? = RM.Mode.CLOSED_LOOP,
        age: Long? = 1,
        freshness: Freshness = Freshness.FRESH,
        pumpSuspended: Boolean = false,
        basal: BasalState = BasalState.None,
        tb: TempBasalNow? = null,
        endsAt: Long? = null,
        aps: Boolean = true
    ) = LoopWords.Input(now, aps, mode, endsAt, pumpSuspended, age, freshness, basal, tb)

    @Test
    fun `closed loop with normal basal shows the minutes and no line`() {
        val r = LoopWords.describe(input())
        assertThat(r.segment).isEqualTo(LoopSegment(LoopGlyph.RING, 1, null, Tone.OK))
        assertThat(r.line).isNull()
        assertThat(r.modeRow).isNull()
        assertThat(r.notRunning).isFalse()
        assertThat(r.notDelivering).isFalse()
    }

    @Test
    fun `loop age is amber from 6 and red from 15 minutes on every screen`() {
        assertThat(LoopWords.ageTone(5)).isEqualTo(Tone.OK)
        assertThat(LoopWords.ageTone(6)).isEqualTo(Tone.AMBER)
        assertThat(LoopWords.ageTone(14)).isEqualTo(Tone.AMBER)
        assertThat(LoopWords.ageTone(15)).isEqualTo(Tone.RED)
        assertThat(LoopWords.ageTone(null)).isEqualTo(Tone.GREY)
    }

    @Test
    fun `after a restart the loop age is unknown, never a fake OK`() {
        val r = LoopWords.describe(input(age = null))
        assertThat(r.segment.word).isEqualTo(LoopWord.UNKNOWN)
        assertThat(r.segment.tone).isEqualTo(Tone.GREY)
        assertThat(r.segment.minutes).isNull()
        assertThat(LoopWords.loopAgeMinutes(true, null, now)).isNull()
        assertThat(LoopWords.loopAgeMinutes(false, now - 60_000, now)).isNull()
        assertThat(LoopWords.loopAgeMinutes(true, now - 7 * 60_000 - 5_000, now)).isEqualTo(7)
    }

    @Test
    fun `adding insulin, stopped basal and lowered basal are worded`() {
        assertThat(LoopWords.describe(input(basal = BasalState.High(2.1, 150))).line).isEqualTo(LoopLine.AddingInsulin(2.1, null, null))
        assertThat(LoopWords.describe(input(basal = BasalState.Smb(0.4, 2))).line).isEqualTo(LoopLine.AddingInsulin(null, 0.4, 2))
        assertThat(LoopWords.describe(input(basal = BasalState.Zero(34))).line).isEqualTo(LoopLine.StoppedBasal(now - 34 * 60_000L, false))
        assertThat(LoopWords.describe(input(basal = BasalState.Quiet(0.3, 40, lower = true))).line).isEqualTo(LoopLine.LoweredBasal(0.3))
    }

    @Test
    fun `old glucose shows a dashed ring and what the pump delivers now`() {
        val tb = TempBasalNow(0.6, now + 10 * 60_000)
        val r = LoopWords.describe(input(age = 20, freshness = Freshness.STALE, tb = tb))
        assertThat(r.segment).isEqualTo(LoopSegment(LoopGlyph.DASHED_RING, 20, null, Tone.RED))
        // S13: the loop waits for glucose, the line is amber with that reason (a stall is red, see below)
        assertThat(r.line).isEqualTo(LoopLine.PumpNow(tb, waitsForGlucose = true))
        assertThat(r.line!!.tone).isEqualTo(Tone.AMBER)
        assertThat(r.notRunning).isFalse()
    }

    @Test
    fun `old glucose never shows a calm ring - the dashed ring is at least amber (SF3)`() {
        val r = LoopWords.describe(input(age = 2, freshness = Freshness.STALE))
        assertThat(r.segment.glyph).isEqualTo(LoopGlyph.DASHED_RING)
        assertThat(r.segment.tone).isEqualTo(Tone.AMBER)
    }

    /** Safety review M1: open loop and LGS still run the loop, so a stall is shown and row 2 comes */
    @Test
    fun `open loop and LGS keep the loop age - amber from 6, red and not running from 15 minutes`() {
        listOf(RM.Mode.OPEN_LOOP to LoopWord.OPEN, RM.Mode.CLOSED_LOOP_LGS to LoopWord.LGS).forEach { (mode, word) ->
            LoopWords.describe(input(mode = mode, age = 3)).let {
                assertThat(it.segment).isEqualTo(LoopSegment(LoopGlyph.OPEN_RING, null, word, Tone.AMBER))
                assertThat(it.notRunning).isFalse()
            }
            LoopWords.describe(input(mode = mode, age = 7)).let {
                assertThat(it.segment).isEqualTo(LoopSegment(LoopGlyph.OPEN_RING, 7, word, Tone.AMBER))
                assertThat(it.notRunning).isFalse()
            }
            LoopWords.describe(input(mode = mode, age = 15)).let {
                assertThat(it.segment).isEqualTo(LoopSegment(LoopGlyph.BROKEN_RING, 15, word, Tone.RED))
                assertThat(it.notRunning).isTrue()
            }
            // old glucose: the loop does not act anyway, so no "not running" (the stale states say it)
            LoopWords.describe(input(mode = mode, age = 40, freshness = Freshness.STALE)).let {
                assertThat(it.notRunning).isFalse()
                assertThat(it.segment.minutes).isEqualTo(40)
            }
        }
    }

    @Test
    fun `fresh glucose but no loop run for 15 minutes is the not-running case`() {
        val r = LoopWords.describe(input(age = 16))
        assertThat(r.segment.glyph).isEqualTo(LoopGlyph.BROKEN_RING)
        assertThat(r.segment.tone).isEqualTo(Tone.RED)
        assertThat(r.notRunning).isTrue()
        assertThat(LoopWords.describe(input(age = 14)).notRunning).isFalse()
    }

    @Test
    fun `a user pause is amber Paused with a row, and insulin still flows`() {
        val r = LoopWords.describe(input(mode = RM.Mode.SUSPENDED_BY_USER, endsAt = now + 3_600_000))
        assertThat(r.segment).isEqualTo(LoopSegment(LoopGlyph.PAUSE, null, LoopWord.PAUSED, Tone.AMBER))
        assertThat(r.modeRow).isEqualTo(ContextRow.Paused(now + 3_600_000))
        assertThat(r.notDelivering).isFalse()
    }

    @Test
    fun `clock change pause and super bolus are pauses, not stops`() {
        assertThat(LoopWords.describe(input(mode = RM.Mode.SUSPENDED_BY_DST)).modeRow).isInstanceOf(ContextRow.ClockChangePause::class.java)
        assertThat(LoopWords.describe(input(mode = RM.Mode.SUPER_BOLUS)).modeRow).isInstanceOf(ContextRow.SuperBolus::class.java)
        listOf(RM.Mode.SUSPENDED_BY_USER, RM.Mode.SUSPENDED_BY_DST, RM.Mode.SUPER_BOLUS).forEach {
            val r = LoopWords.describe(input(mode = it))
            assertThat(r.segment.word).isEqualTo(LoopWord.PAUSED)
            assertThat(r.segment.glyph).isEqualTo(LoopGlyph.PAUSE)
            assertThat(r.notDelivering).isFalse()
        }
    }

    @Test
    fun `a pod fault or a suspended pump is red Stopped and nothing flows`() {
        listOf(input(pumpSuspended = true), input(mode = RM.Mode.SUSPENDED_BY_PUMP)).forEach {
            val r = LoopWords.describe(it)
            assertThat(r.segment).isEqualTo(LoopSegment(LoopGlyph.STOP, null, LoopWord.STOPPED, Tone.RED))
            assertThat(r.notDelivering).isTrue()
        }
    }

    @Test
    fun `disconnect, disabled, open loop and LGS`() {
        LoopWords.describe(input(mode = RM.Mode.DISCONNECTED_PUMP)).let {
            assertThat(it.segment).isEqualTo(LoopSegment(LoopGlyph.PLUG, null, LoopWord.OFF, Tone.RED))
            assertThat(it.modeRow).isInstanceOf(ContextRow.Disconnected::class.java)
            assertThat(it.modeRow!!.tone).isEqualTo(Tone.RED)
        }
        LoopWords.describe(input(mode = RM.Mode.DISABLED_LOOP)).let {
            assertThat(it.segment).isEqualTo(LoopSegment(LoopGlyph.CROSS, null, LoopWord.OFF, Tone.RED))
            assertThat(it.line).isEqualTo(LoopLine.Disabled)
        }
        LoopWords.describe(input(mode = RM.Mode.OPEN_LOOP)).let {
            assertThat(it.segment.word).isEqualTo(LoopWord.OPEN)
            assertThat(it.line).isEqualTo(LoopLine.OpenLoop)
        }
        LoopWords.describe(input(mode = RM.Mode.CLOSED_LOOP_LGS)).let {
            assertThat(it.segment.word).isEqualTo(LoopWord.LGS)
            assertThat(it.line).isEqualTo(LoopLine.Lgs)
        }
    }

    @ParameterizedTest
    @EnumSource(RM.Mode::class)
    fun `every running mode has a segment with a glyph and either minutes or a word`(mode: RM.Mode) {
        val r = LoopWords.describe(input(mode = mode))
        assertThat(r.segment.minutes != null || r.segment.word != null).isTrue()
    }

    @Test
    fun `without APS the loop segment is unknown`() {
        assertThat(LoopWords.describe(input(aps = false)).segment.word).isEqualTo(LoopWord.UNKNOWN)
    }

    /**
     * The words, not only the enums: a pause (by the user, after a clock change, for a super bolus) keeps the normal
     * basal (PumpCommandGate), so its texts never say that insulin stops, in English or German. Only the disconnect
     * row says "no insulin".
     */
    @Test
    fun `pause rows never say insulin stops`() {
        val pauseKeys = listOf(
            "kusi_calm_row_paused", "kusi_calm_row_paused_until", "kusi_calm_row_paused_sub",
            "kusi_calm_row_clock_change", "kusi_calm_row_clock_change_until",
            "kusi_calm_row_super_bolus", "kusi_calm_row_super_bolus_until", "kusi_calm_row_super_bolus_sub",
            "kusi_calm_loop_paused"
        )
        val forbidden = listOf("insulin stop", "no insulin", "stops insulin", "insulin off", "kein insulin", "insulin gestoppt", "insulin aus", "stopp")
        listOf("values", "values-de").forEach { dir ->
            val strings = readStrings(dir)
            pauseKeys.forEach { key ->
                val text = strings[key] ?: error("$dir: $key missing")
                forbidden.forEach { assertThat(text.lowercase()).doesNotContain(it) }
            }
            assertThat(strings["kusi_calm_row_paused_sub"]!!.lowercase()).containsMatch("basal")
        }
        assertThat(readStrings("values")["kusi_calm_row_disconnected_sub"]!!.lowercase()).contains("no insulin")
    }

    private fun readStrings(dir: String): Map<String, String> {
        val file = listOf("src/main/res/$dir/strings_calm_home.xml", "kusi/calmhome/src/main/res/$dir/strings_calm_home.xml")
            .map { File(it) }.firstOrNull { it.isFile } ?: error("strings of $dir not found from ${File("").absolutePath}")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        return (0 until nodes.length).associate { k -> (nodes.item(k) as Element).let { it.getAttribute("name") to it.textContent } }
    }
}
