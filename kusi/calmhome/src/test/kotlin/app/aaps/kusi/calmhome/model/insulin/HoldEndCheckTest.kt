package app.aaps.kusi.calmhome.model.insulin

import app.aaps.kusi.calmhome.model.DialogsOnlyReason
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.InsulinLock
import app.aaps.kusi.calmhome.model.insulin.HoldEndCheck.Kind
import app.aaps.kusi.calmhome.model.insulin.HoldEndCheck.Refusal
import app.aaps.kusi.widget.WidgetLogic
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** ENGINEERING_PLAN §7.7: the re-check at the end of the hold, on fresh data. It can only refuse */
class HoldEndCheckTest {

    private val now = 1_800_000_000_000L
    private val min = 60_000L
    private val bolus = 7L to now - 40 * min

    private fun snap(
        bg: Double? = 140.0,
        bgAgeMin: Long = 2,
        pumpInit: Boolean = true,
        suspended: Boolean = false,
        queue: Boolean = false,
        lastBolusAt: Long? = now - 40 * min,
        appInit: Boolean = true
    ) = WidgetLogic.BolusInput(
        aps = true, appInitialized = appInit, pumpInitialized = pumpInit, suspended = suspended, bolusInQueue = queue,
        bgMgdl = bg, bgTimestamp = bg?.let { now - bgAgeMin * min }, now = now, lastBolusAt = lastBolusAt
    )

    private fun check(
        kind: Kind,
        availability: InsulinAvailability = InsulinAvailability.Normal,
        atOpen: DialogsOnlyReason? = null,
        snapshot: WidgetLogic.BolusInput? = snap(),
        newest: Pair<Long, Long>? = bolus,
        shown: Pair<Long, Long>? = bolus,
        lastBg: Long? = now - 2 * min,
        delta: Double? = 1.0
    ) = HoldEndCheck.check(kind, availability, atOpen, snapshot, newest, shown, lastBg, delta, now)

    @Test
    fun `nothing changed - every kind passes`() {
        Kind.entries.forEach { assertThat(check(it)).isNull() }
    }

    @Test
    fun `a lock that came up refuses every kind, viewing only too`() {
        Kind.entries.forEach {
            assertThat(check(it, InsulinAvailability.Locked(InsulinLock.POD_FAULT))).isEqualTo(Refusal.Locked(InsulinLock.POD_FAULT))
            assertThat(check(it, InsulinAvailability.Locked(InsulinLock.BOLUS_RUNNING))).isEqualTo(Refusal.Locked(InsulinLock.BOLUS_RUNNING))
            assertThat(check(it, InsulinAvailability.ViewingOnly)).isEqualTo(Refusal.Locked(InsulinLock.NOT_ALLOWED))
        }
    }

    @Test
    fun `dialogs only - quick is refused, old glucose sends a sensor dose back, a new reason refuses`() {
        val late = InsulinAvailability.DialogsOnly(DialogsOnlyReason.LOOP_LATE)
        assertThat(check(Kind.QUICK, late, atOpen = DialogsOnlyReason.LOOP_LATE)).isEqualTo(Refusal.QuickOff(DialogsOnlyReason.LOOP_LATE))
        assertThat(check(Kind.WIZARD_SENSOR, InsulinAvailability.DialogsOnly(DialogsOnlyReason.GLUCOSE_OLD), atOpen = null)).isEqualTo(Refusal.GlucoseOld)
        assertThat(check(Kind.OWN, late, atOpen = null)).isEqualTo(Refusal.Changed(DialogsOnlyReason.LOOP_LATE))
        // the same reason as when the confirm opened: allowed (dialogs-only allows the dialog paths)
        assertThat(check(Kind.OWN, late, atOpen = DialogsOnlyReason.LOOP_LATE)).isNull()
    }

    @Test
    fun `the widget's blocks on fresh data - a running bolus, a bolus a minute ago, starting`() {
        Kind.entries.forEach {
            assertThat(check(it, snapshot = snap(queue = true))).isEqualTo(Refusal.Block(WidgetLogic.Block.BOLUS_RUNNING))
            assertThat(check(it, snapshot = snap(lastBolusAt = now - 30_000L))).isEqualTo(Refusal.Block(WidgetLogic.Block.RECENT_BOLUS))
            assertThat(check(it, snapshot = snap(appInit = false))).isEqualTo(Refusal.Block(WidgetLogic.Block.NOT_INITIALIZED))
        }
    }

    @Test
    fun `old glucose refuses only the sensor-based kinds`() {
        val old = snap(bgAgeMin = 15)
        assertThat(check(Kind.WIZARD_SENSOR, snapshot = old)).isEqualTo(Refusal.GlucoseOld)
        assertThat(check(Kind.QUICK, snapshot = old)).isEqualTo(Refusal.GlucoseOld)
        listOf(Kind.WIZARD_FINGERSTICK, Kind.WIZARD_NO_BG, Kind.OWN, Kind.PEN).forEach {
            assertThat(check(it, snapshot = old, lastBg = now - 15 * min)).isNull()
        }
    }

    @Test
    fun `a low never refuses - the confirm warned (owner, 30 Nov 2026)`() {
        // fresh low: every kind passes the end check (the widget's LOW block is the only block and it is ignored)
        Kind.entries.forEach { assertThat(check(it, snapshot = snap(bg = 60.0), lastBg = now - 2 * min)).isNull() }
        // the other blocks after the ignored LOW still count
        Kind.entries.forEach {
            assertThat(check(it, snapshot = snap(bg = 60.0, queue = true))).isEqualTo(Refusal.Block(WidgetLogic.Block.BOLUS_RUNNING))
        }
        // a stale low: old glucose for the sensor-based kinds (as any stale reading), nothing for the others
        assertThat(check(Kind.WIZARD_SENSOR, snapshot = snap(bg = 60.0, bgAgeMin = 20))).isEqualTo(Refusal.GlucoseOld)
        assertThat(check(Kind.QUICK, snapshot = snap(bg = 60.0, bgAgeMin = 20))).isEqualTo(Refusal.GlucoseOld)
        assertThat(check(Kind.OWN, snapshot = snap(bg = 60.0, bgAgeMin = 20), lastBg = now - 20 * min)).isNull()
        // the quick amounts' falling-fast refusal stays in a low
        assertThat(check(Kind.QUICK, snapshot = snap(bg = 60.0), delta = -10.0)).isEqualTo(Refusal.FallingFast)
    }

    @Test
    fun `sensor-based - the reading must be younger than 9 min at the end of the hold`() {
        assertThat(check(Kind.WIZARD_SENSOR, lastBg = now - 9 * min)).isEqualTo(Refusal.GlucoseOld)
        assertThat(check(Kind.WIZARD_SENSOR, lastBg = now - 9 * min + 1000)).isNull()
        assertThat(check(Kind.QUICK, lastBg = null)).isEqualTo(Refusal.GlucoseOld)
    }

    @Test
    fun `the pump blocks do not apply to a pen record`() {
        assertThat(check(Kind.PEN, snapshot = snap(pumpInit = false))).isNull()
        assertThat(check(Kind.PEN, snapshot = snap(suspended = true))).isNull()
        assertThat(check(Kind.OWN, snapshot = snap(pumpInit = false))).isEqualTo(Refusal.Block(WidgetLogic.Block.PUMP_NOT_READY))
        assertThat(check(Kind.QUICK, snapshot = snap(suspended = true))).isEqualTo(Refusal.Block(WidgetLogic.Block.SUSPENDED))
    }

    @Test
    fun `a bolus given or recorded meanwhile refuses`() {
        Kind.entries.forEach { assertThat(check(it, newest = 8L to now - min)).isEqualTo(Refusal.BolusMeanwhile) }
    }

    @Test
    fun `quick - falling fast or an unknown trend refuses`() {
        assertThat(check(Kind.QUICK, delta = -10.0)).isEqualTo(Refusal.FallingFast)
        assertThat(check(Kind.QUICK, delta = null)).isEqualTo(Refusal.TrendUnknown)
        assertThat(check(Kind.WIZARD_SENSOR, delta = -15.0)).isNull()
    }

    @Test
    fun `a client has no snapshot - the master checks again`() {
        assertThat(check(Kind.OWN, snapshot = null, newest = null, shown = null)).isNull()
    }
}
