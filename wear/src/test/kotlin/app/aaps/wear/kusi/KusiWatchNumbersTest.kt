package app.aaps.wear.kusi

import app.aaps.wear.data.ComplicationData
import app.aaps.wear.interaction.actions.QuickBolusPicker
import app.aaps.wear.watchfaces.common.FaceState
import app.aaps.wear.watchfaces.glass.GlassFaceLogic
import app.aaps.wear.watchfaces.orbit.OrbitFaceLogic
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.util.Locale

/**
 * KUSI WA11 (comma decimals on the watch in German) and IF05 ("IE" instead of "U" in German). Display only: the phone's
 * strings get the watch's separator and unit word, nothing is parsed back, and no number can change its value.
 */
class KusiWatchNumbersTest {

    private val deCH = Locale.forLanguageTag("de-CH")
    private val deDE = Locale.GERMANY
    private val deAT = Locale.forLanguageTag("de-AT")
    private val en = Locale.US
    private val enGB = Locale.UK
    private val fr = Locale.FRANCE

    @Test fun `German has the comma in every region, de-CH too`() {
        // the platform's de-CH writes a dot; the kusi watch screens write the comma like the phone's kusi screens
        assertThat(java.text.DecimalFormatSymbols.getInstance(deCH).decimalSeparator).isEqualTo('.')
        assertThat(KusiWatchNumbers.separator(deCH)).isEqualTo(',')
        assertThat(KusiWatchNumbers.separator(deDE)).isEqualTo(',')
        assertThat(KusiWatchNumbers.separator(deAT)).isEqualTo(',')
        // other languages keep their own
        assertThat(KusiWatchNumbers.separator(en)).isEqualTo('.')
        assertThat(KusiWatchNumbers.separator(enGB)).isEqualTo('.')
        assertThat(KusiWatchNumbers.separator(fr)).isEqualTo(',')
        assertThat(KusiWatchNumbers.symbols(deCH).decimalSeparator).isEqualTo(',')
    }

    @Test fun `fixed decimals with the kusi separator`() {
        assertThat(KusiWatchNumbers.fixed(1.5, 1, deCH)).isEqualTo("1,5")
        assertThat(KusiWatchNumbers.fixed(10.0, 2, deDE)).isEqualTo("10,00")
        assertThat(KusiWatchNumbers.fixed(1.5, 1, en)).isEqualTo("1.5")
        assertThat(KusiWatchNumbers.fixed(0.25, 2, fr)).isEqualTo("0,25")
    }

    @Test fun `the phone's numbers get the comma, conservatively`() {
        assertThat(KusiWatchNumbers.decimals("6.4", deCH)).isEqualTo("6,4")
        assertThat(KusiWatchNumbers.decimals("+0.1", deCH)).isEqualTo("+0,1")
        assertThat(KusiWatchNumbers.decimals("-0.25", deCH)).isEqualTo("-0,25")
        assertThat(KusiWatchNumbers.decimals("TT 5.6 · 0.85U/h", deCH)).isEqualTo("TT 5,6 · 0,85U/h")
        // already German, a thousands separator, no number, an integer: unchanged
        assertThat(KusiWatchNumbers.decimals("6,4", deCH)).isEqualTo("6,4")
        assertThat(KusiWatchNumbers.decimals("1,234.5", deCH)).isEqualTo("1,234.5")
        assertThat(KusiWatchNumbers.decimals("---", deCH)).isEqualTo("---")
        assertThat(KusiWatchNumbers.decimals("117", deCH)).isEqualTo("117")
        assertThat(KusiWatchNumbers.decimals("v3.4", deCH)).isEqualTo("v3,4")
        // a dot that is not between digits stays ("Min." / end of sentence)
        assertThat(KusiWatchNumbers.decimals("5 Min.", deCH)).isEqualTo("5 Min.")
        // English watch: unchanged
        assertThat(KusiWatchNumbers.decimals("6.4", en)).isEqualTo("6.4")
    }

    @Test fun `in German the insulin unit after a number reads IE`() {
        assertThat(KusiWatchNumbers.units("0,50 U", deCH)).isEqualTo("0,50 IE")
        assertThat(KusiWatchNumbers.units("1,25U", deCH)).isEqualTo("1,25IE")
        assertThat(KusiWatchNumbers.units("0,85U/h", deCH)).isEqualTo("0,85IE/h")
        assertThat(KusiWatchNumbers.units("120U", deCH)).isEqualTo("120IE")
        assertThat(KusiWatchNumbers.units("Bolus: 0,50 U", deCH)).isEqualTo("Bolus: 0,50 IE")
        // never inside a word, never without a number in front
        assertThat(KusiWatchNumbers.units("12 Uhr", deCH)).isEqualTo("12 Uhr")
        assertThat(KusiWatchNumbers.units("5 Units", deCH)).isEqualTo("5 Units")
        assertThat(KusiWatchNumbers.units("U", deCH)).isEqualTo("U")
        assertThat(KusiWatchNumbers.units("IOB", deCH)).isEqualTo("IOB")
        // a German phone already sends "IE" / "E": unchanged
        assertThat(KusiWatchNumbers.units("0,50 IE", deCH)).isEqualTo("0,50 IE")
        assertThat(KusiWatchNumbers.units("0,85E/h", deCH)).isEqualTo("0,85E/h")
        // English: "U"
        assertThat(KusiWatchNumbers.units("0.50 U", en)).isEqualTo("0.50 U")
    }

    @Test fun `the phone's confirm lines as the watch shows them`() {
        val lines = listOf("NORMAL" to "Bolus: 0.50 U", "INFO" to "IOB 1.20 U → 1.70 U", "WARNING" to "Glucose 6.4 mmol/L")
        assertThat(KusiWatchNumbers.lines(lines, deCH)).containsExactly(
            "NORMAL" to "Bolus: 0,50 IE", "INFO" to "IOB 1,20 IE → 1,70 IE", "WARNING" to "Glucose 6,4 mmol/L"
        ).inOrder()
        assertThat(KusiWatchNumbers.lines(lines, en)).isEqualTo(lines)
    }

    @Test fun `the phone's prime-fill confirm message, and only that message`() {
        val fill = app.aaps.core.interfaces.rx.weardata.EventData.ActionFillConfirmed(0.7).serialize()
        // AAPS in English, German watch (review F2): the watch's own "0,7 IE" page, then the phone's message
        assertThat(KusiWatchNumbers.confirmMessage("Prime/Fill: 0.70 U", fill, deCH)).isEqualTo("Prime/Fill: 0,70 IE")
        assertThat(KusiWatchNumbers.confirmMessage("Prime/Fill: 0.70 U\nConstraint applied!", fill, deDE))
            .isEqualTo("Prime/Fill: 0,70 IE\nConstraint applied!")
        // a German phone already sends the comma and "IE"; an English watch keeps the phone's text
        assertThat(KusiWatchNumbers.confirmMessage("Füllen/Vorfüllen: 0,70 IE", fill, deCH)).isEqualTo("Füllen/Vorfüllen: 0,70 IE")
        assertThat(KusiWatchNumbers.confirmMessage("Prime/Fill: 0.70 U", fill, en)).isEqualTo("Prime/Fill: 0.70 U")
        // any other message is shown as sent: dotted dates must not become "01,12"
        val tdd = "01.12. 24.50 U\n30.11. 22.10 U"
        val other = app.aaps.core.interfaces.rx.weardata.EventData.ActionTddStatus(0L).serialize()
        assertThat(KusiWatchNumbers.confirmMessage(tdd, other, deCH)).isEqualTo(tdd)
        assertThat(KusiWatchNumbers.confirmMessage(tdd, "", deCH)).isEqualTo(tdd)
        assertThat(KusiWatchNumbers.confirmMessage(tdd, "not json", deCH)).isEqualTo(tdd)
        assertThat(KusiWatchNumbers.confirmMessage("", fill, deCH)).isEqualTo("")
    }

    private fun data(sgv: String = "6.4", delta: String = "+0.1", iob: String = "1.20U", basal: String = "0.85U/h", reservoir: String = "120U"): ComplicationData {
        val d = ComplicationData()
        return d.copy(
            bgData = d.bgData.copy(timeStamp = 1L, sgvString = sgv, delta = delta, deltaDetailed = "+0.12", avgDelta = "+0.1", avgDeltaDetailed = "+0.08", sgv = 115.0),
            statusData = d.statusData.copy(iobSum = iob, iobDetail = "(0.80|0.40)", cob = "12.5g", currentBasal = basal, reservoirString = reservoir, tempTarget = "5.6", bgi = "-0.3")
        )
    }

    @Test fun `localize - an English phone on a German watch`() {
        val l = KusiWatchNumbers.localize(data(), deCH)
        assertThat(l.bgData.sgvString).isEqualTo("6,4")
        assertThat(l.bgData.delta).isEqualTo("+0,1")
        assertThat(l.bgData.deltaDetailed).isEqualTo("+0,12")
        assertThat(l.bgData.avgDelta).isEqualTo("+0,1")
        assertThat(l.bgData.avgDeltaDetailed).isEqualTo("+0,08")
        assertThat(l.statusData.iobSum).isEqualTo("1,20IE")
        assertThat(l.statusData.iobDetail).isEqualTo("(0,80|0,40)")
        assertThat(l.statusData.cob).isEqualTo("12,5g")
        assertThat(l.statusData.currentBasal).isEqualTo("0,85IE/h")
        assertThat(l.statusData.reservoirString).isEqualTo("120IE")
        assertThat(l.statusData.tempTarget).isEqualTo("5,6")
        assertThat(l.statusData.bgi).isEqualTo("-0,3")
        // the numbers the watch computes with are untouched
        assertThat(l.bgData.sgv).isEqualTo(115.0)
        assertThat(l.bgData.timeStamp).isEqualTo(1L)
        assertThat(l.statusData.reservoir).isEqualTo(data().statusData.reservoir)
        assertThat(l.statusData.cobValue).isEqualTo(data().statusData.cobValue)
    }

    @Test fun `localize - only the BG strings differ, still copied (SingleBg equals compares only time and colour)`() {
        val d = data(iob = "1,20IE", basal = "0,85IE/h", reservoir = "120IE")
        val l = KusiWatchNumbers.localize(d.copy(statusData = d.statusData.copy(iobDetail = "", cob = "12g", tempTarget = "--", bgi = "--")), deCH)
        assertThat(l.bgData.sgvString).isEqualTo("6,4")
        assertThat(l.bgData.delta).isEqualTo("+0,1")
    }

    @Test fun `localize - nothing to change gives the same data, an English watch too`() {
        val german = data(sgv = "6,4", delta = "+0,1", iob = "1,20IE", basal = "0,85IE/h", reservoir = "120IE")
        val g = german.copy(
            bgData = german.bgData.copy(deltaDetailed = "+0,12", avgDelta = "+0,1", avgDeltaDetailed = "+0,08"),
            statusData = german.statusData.copy(iobDetail = "(0,80|0,40)", cob = "12,5g", tempTarget = "5,6", bgi = "-0,3")
        )
        assertThat(KusiWatchNumbers.localize(g, deCH)).isSameInstanceAs(g)
        val e = data()
        assertThat(KusiWatchNumbers.localize(e, en)).isSameInstanceAs(e)
    }

    @Test fun `the faces' units and spacing`() {
        assertThat(FaceState.spacedUnit("0,85IE/h")).isEqualTo("0,85 IE/h")
        assertThat(FaceState.spacedUnit("1,20IE")).isEqualTo("1,20 IE")
        assertThat(FaceState.spacedUnit("0,85U/h")).isEqualTo("0,85 U/h")
        assertThat(FaceState.spacedUnit("120%")).isEqualTo("120 %")
        // Orbit's BASAL disc: the number only ("IE/h" first, the old code left "0,85 I")
        assertThat(OrbitFaceLogic.basalValue("0,85 IE/h")).isEqualTo("0,85")
        assertThat(OrbitFaceLogic.basalValue("0,85IE/h")).isEqualTo("0,85")
        assertThat(OrbitFaceLogic.basalValue("0.00 U/h")).isEqualTo("0.00")
        assertThat(OrbitFaceLogic.basalBall("0,85IE/h", tbrHint = false, unit = "IE/h").label).isEqualTo("IE/h")
        assertThat(OrbitFaceLogic.basalBall("0.85U/h", tbrHint = false).label).isEqualTo("U/h")
        // Glass's basal: a space before the unit
        assertThat(GlassFaceLogic.basalText("1,35IE/h")).isEqualTo("1,35 IE/h")
        assertThat(GlassFaceLogic.basalText("1,35U/h")).isEqualTo("1,35 U/h")
        // the bolus ball: the comma in de-CH too
        assertThat(FaceState.bolusAmountText(0.5, deCH)).isEqualTo("+0,5")
        assertThat(FaceState.bolusAmountText(1.0, en)).isEqualTo("+1.0")
    }

    /**
     * The faces hand the localized data to their bolus ball guard (Halo, Glass, Orbit read `data`); the quick-bolus picker
     * keeps the raw data for its guard and localizes only its header. Either way the guard must read the same: times,
     * BG numbers and the IOB words the first-start and no-profile checks look for ("IOB", "") are never touched.
     */
    @Test fun `localize never changes what the bolus guards read`() {
        val now = 1_795_870_980_000L
        for (iob in listOf("", "IOB", "1.20", "-0.05", "0.00")) for (locale in listOf(deCH, deDE, en, fr)) {
            val raw = data(iob = iob).let { d -> d.copy(lastUpdateTimestamp = now - 60_000L, bgData = d.bgData.copy(timeStamp = now - 120_000L, sgvLevel = -1L, slopeArrow = "FortyFiveDown", deltaMgdl = -4.0, sgv = 68.0)) }
            val shown = KusiWatchNumbers.localize(raw, locale)
            val amounts = listOf(0.5, 1.0)
            assertThat(QuickBolusPicker.snapshot(shown, now, prefOn = true, wearControl = true, maxBolus = 2.0, amounts = amounts))
                .isEqualTo(QuickBolusPicker.snapshot(raw, now, prefOn = true, wearControl = true, maxBolus = 2.0, amounts = amounts))
            assertThat(FaceState.firstStart(shown.bgData.timeStamp, 0L, shown.statusData.iobSum)).isEqualTo(FaceState.firstStart(raw.bgData.timeStamp, 0L, raw.statusData.iobSum))
            assertThat(FaceState.firstStart(0L, 0L, shown.statusData.iobSum)).isEqualTo(FaceState.firstStart(0L, 0L, raw.statusData.iobSum))
            assertThat(shown.statusData.iobSum.isEmpty()).isEqualTo(raw.statusData.iobSum.isEmpty())
            assertThat(shown.lastUpdateTimestamp).isEqualTo(raw.lastUpdateTimestamp)
            assertThat(shown.bgData.sgv).isEqualTo(raw.bgData.sgv)
            assertThat(shown.bgData.deltaMgdl).isEqualTo(raw.bgData.deltaMgdl)
            assertThat(shown.bgData.slopeArrow).isEqualTo(raw.bgData.slopeArrow)
            assertThat(shown.bgData.sgvLevel).isEqualTo(raw.bgData.sgvLevel)
        }
    }
}
