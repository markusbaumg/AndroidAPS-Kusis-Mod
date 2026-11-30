package app.aaps.kusi.calmhome.model

import app.aaps.kusi.calmhome.ui.ShipFixtures
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import java.util.Locale

/**
 * Swipe to dismiss in the slot and the mapper (CHANGE 3, DISMISS_SPEC §1, §4, §9; FINAL_SPEC §14): a hidden kind falls
 * to the next rung, the family rules, rows of priority 1 and 2 are never hidden, the loop line's place, the timers, and
 * the invariant: a dismissal changes only the slot (and a hidden mode row's line), never the hero, the light, the locks,
 * the facts, Insulin or the safety folds. Synthetic data (the ship fixtures).
 */
class RowDismissSlotTest {

    private val en = Locale.ENGLISH
    private val screens = ShipFixtures.screens(en).associateBy { it.name }
    private val min = 60_000L

    private fun slot(
        range: GlucoseRange? = GlucoseRange.IN_RANGE, glucoseOld: Boolean = false, carbsReq: Int = 0, eat: Boolean = false,
        mode: ContextRow.ModeRow? = null, quality: BgQuality = BgQuality.OK, tir: Int? = null, podFault: Boolean = false,
        loopNotRunning: Boolean = false, pumpUnreachable: Boolean = false, bolus: ContextRow.BolusRunning? = null, podSuspended: Boolean = false
    ) = ContextSlot.Input(
        bolus, podFault, loopNotRunning, null, pumpUnreachable, range, glucoseOld, if (glucoseOld) 20 else 1, carbsReq, eat, mode,
        podSuspended = podSuspended, bgQuality = quality, inRange24h = tir
    )

    @Test
    fun `a hidden kind falls to the next rung - first match of the rest wins`() {
        val i = slot(range = GlucoseRange.LOW, eat = true, mode = ContextRow.Paused(null), tir = 87)
        assertThat(ContextSlot.pick(i)).isInstanceOf(ContextRow.Low::class.java)
        assertThat(ContextSlot.pick(i, setOf(RowDismiss.Kind.LOW))).isEqualTo(ContextRow.EatReminder)
        assertThat(ContextSlot.pick(i, setOf(RowDismiss.Kind.LOW, RowDismiss.Kind.EAT_REMINDER))).isEqualTo(ContextRow.Paused(null))
        // review 1610 F2: "In range 24 h" never stands in for a hidden row (never cheerful under a red number)
        assertThat(ContextSlot.pick(i, setOf(RowDismiss.Kind.LOW, RowDismiss.Kind.EAT_REMINDER, RowDismiss.Kind.MODE))).isNull()
        assertThat(ContextSlot.pick(i, RowDismiss.Kind.entries.toSet())).isNull()
        val q = slot(quality = BgQuality.DOUBLED)
        assertThat(ContextSlot.pick(q, setOf(RowDismiss.Kind.BG_QUALITY))).isNull()
        val stale = slot(range = GlucoseRange.IN_RANGE, glucoseOld = true, tir = 80)
        assertThat(ContextSlot.pick(stale, setOf(RowDismiss.Kind.NO_GLUCOSE))).isNull()
    }

    @Test
    fun `review 1610 F2 - In range 24 h shows behind a held dismissal only where it is the row anyway`() {
        // a hidden LOW during the low: empty slot, not "In range 24 h"
        val low = slot(range = GlucoseRange.LOW, tir = 87)
        assertThat(ContextSlot.pick(low)).isInstanceOf(ContextRow.Low::class.java)
        assertThat(ContextSlot.pick(low, setOf(RowDismiss.Kind.LOW))).isNull()
        // URGENT LOW is never hidden (owner, 30 Nov 2026), whatever is held
        val urgent = slot(range = GlucoseRange.URGENT_LOW, tir = 87)
        assertThat(ContextSlot.pick(urgent, setOf(RowDismiss.Kind.LOW))).isEqualTo(ContextRow.Low(urgent = true, carbsReq = 0, stale = false))
        // a held LOW dismissal out of the low (glucose 72, not yet 76): the row is "In range 24 h" anyway, it shows
        val after = slot(range = GlucoseRange.IN_RANGE, tir = 87)
        assertThat(ContextSlot.pick(after, setOf(RowDismiss.Kind.LOW))).isEqualTo(ContextRow.InRange24h(87))
        // a hidden mode row or eat reminder: empty too (one rule, never a stand-in)
        assertThat(ContextSlot.pick(slot(eat = true, tir = 87), setOf(RowDismiss.Kind.EAT_REMINDER))).isNull()
        // the next abnormal rung still shows behind a hidden one
        assertThat(ContextSlot.pick(slot(range = GlucoseRange.LOW, eat = true, tir = 87), setOf(RowDismiss.Kind.LOW))).isEqualTo(ContextRow.EatReminder)
    }

    @Test
    fun `family rules - a hidden LOW also hides Carbs needed while low, a hidden stale low also hides No glucose`() {
        // a fresh low with AAPS asking: never "Carbs needed" in a low behind a hidden LOW row
        val low = slot(range = GlucoseRange.LOW, carbsReq = 15)
        assertThat(ContextSlot.pick(low, setOf(RowDismiss.Kind.LOW))).isNull()
        // a stale low ("Last glucose was low"): no "No glucose" behind it either
        val staleLow = slot(range = GlucoseRange.LOW, glucoseOld = true)
        assertThat(ContextSlot.pick(staleLow)).isEqualTo(ContextRow.Low(urgent = false, carbsReq = 0, stale = true))
        assertThat(ContextSlot.pick(staleLow, setOf(RowDismiss.Kind.LOW))).isNull()
        // out of the low, a held LOW dismissal hides nothing: the carbs row shows
        val after = slot(range = GlucoseRange.IN_RANGE, carbsReq = 15)
        assertThat(ContextSlot.pick(after, setOf(RowDismiss.Kind.LOW))).isEqualTo(ContextRow.CarbsRequired(15))
    }

    @Test
    fun `owner 30 Nov - URGENT LOW is never hidden, whatever is dismissed - fresh or stale, with carbs needed`() {
        val all = RowDismiss.Kind.entries.toSet()
        assertThat(ContextSlot.pick(slot(range = GlucoseRange.URGENT_LOW, carbsReq = 20), all)).isEqualTo(ContextRow.Low(urgent = true, carbsReq = 20, stale = false))
        assertThat(ContextSlot.pick(slot(range = GlucoseRange.URGENT_LOW, glucoseOld = true), all)).isEqualTo(ContextRow.Low(urgent = true, carbsReq = 0, stale = true))
        // LOW is hidden by its dismissal, and its family with it
        assertThat(ContextSlot.pick(slot(range = GlucoseRange.LOW, carbsReq = 20), all)).isNull()
    }

    @Test
    fun `dosing review R9-2 - an old reading under 54 - Last reading was low, never hidden, cannot be dismissed`() {
        val all = RowDismiss.Kind.entries.toSet()
        val old = slot(range = GlucoseRange.LOW, glucoseOld = true, carbsReq = 20).copy(lastUrgent = true)
        assertThat(ContextSlot.pick(old, all)).isEqualTo(ContextRow.Low(urgent = false, carbsReq = 20, stale = true, lastUrgent = true))
        // the mapper: a held stale LOW does not hide it, and the row itself cannot be dismissed
        val low = screens.getValue("03b_low_carbs_required").input
        val stale = low.copy(bgMgdl = 60.0, bgTimestamp = low.now - 13 * min, recentReadings = emptyList())
        val hidden = dismissShown(stale)!!
        assertThat(CalmStateMapper.map(hidden).context).isNull()
        val t = low.now + 2 * min
        val veryLow = hidden.copy(now = t, bgMgdl = 50.0, bgTimestamp = t - 14 * min)
        val s = CalmStateMapper.map(veryLow)
        assertThat(s.context).isInstanceOf(ContextRow.Low::class.java)
        assertThat((s.context as ContextRow.Low).lastUrgent).isTrue()
        assertThat((s.context as ContextRow.Low).stale).isTrue()
        assertThat(s.context).isEqualTo(s.rawContext)
        assertThat(s.hidden).isEmpty()
        assertThat(dismissShown(veryLow)).isNull()
    }

    @Test
    fun `owner 30 Nov - a LOW dismissal never hides a later URGENT LOW - the mapper shows it at once, the dismissal is gone`() {
        val low = screens.getValue("03b_low_carbs_required").input
        val hidden = dismissShown(low)!!
        assertThat(hidden.dismissals.keys).containsExactly(RowDismiss.Kind.LOW)
        assertThat(CalmStateMapper.map(hidden).context).isNull()
        // carbs entered a minute later: the LOW stays hidden (the person is treating it)
        val entered = low.now + min
        val treated = hidden.copy(now = entered, lastCarbs = CarbsRecord(15.0, entered), carbsEntries = setOf(entered))
        assertThat(CalmStateMapper.map(treated).context).isNull()
        assertThat(CalmStateMapper.map(treated).hidden.map { it.kind }).containsExactly(RowDismiss.Kind.LOW)
        // 4 min later the reading is 2,9 (URGENT LOW), still inside the 15 min, carbs on board: the row is back, urgent
        val t = low.now + 5 * min
        val urgent = treated.copy(now = t, bgMgdl = 52.0, bgTimestamp = t, recentReadings = treated.recentReadings + CurvePoint(t, 52.0))
        val s = CalmStateMapper.map(urgent)
        assertThat(s.context).isInstanceOf(ContextRow.Low::class.java)
        assertThat((s.context as ContextRow.Low).urgent).isTrue()
        assertThat(s.context).isEqualTo(s.rawContext)
        assertThat(s.hidden).isEmpty()
        // and it cannot be dismissed itself
        assertThat(dismissShown(urgent)).isNull()
    }

    @Test
    fun `rows of priority 1 and 2 are never hidden, whatever is dismissed`() {
        val all = RowDismiss.Kind.entries.toSet()
        assertThat(ContextSlot.pick(slot(podFault = true, range = GlucoseRange.LOW), all)).isEqualTo(ContextRow.PodFault)
        assertThat(ContextSlot.pick(slot(podSuspended = true), all)).isEqualTo(ContextRow.PodSuspended)
        assertThat(ContextSlot.pick(slot(loopNotRunning = true), all)).isInstanceOf(ContextRow.LoopNotRunning::class.java)
        assertThat(ContextSlot.pick(slot(pumpUnreachable = true), all)).isInstanceOf(ContextRow.PumpNotReached::class.java)
        val bolus = ContextRow.BolusRunning(0.4, 1.0, 40)
        assertThat(ContextSlot.pick(slot(bolus = bolus), all)).isEqualTo(bolus)
    }

    /** [i] with the shown row dismissed (the store's path, pure), null = nothing to dismiss */
    private fun dismissShown(i: CalmInput): CalmInput? {
        val row = CalmStateMapper.map(i).context ?: return null
        val d = RowDismiss.dismiss(row, RowDismiss.Now.of(i)) ?: return null
        return when (val s = d.snapshot) {
            is RowDismiss.Snapshot.Carbs -> i.copy(carbsAck = s.ack)
            else                         -> i.copy(dismissals = i.dismissals + (d.kind to d))
        }
    }

    /** Every ship fixture, plus states that carry each kind */
    private fun inputs(): Map<String, CalmInput> {
        val base = screens.getValue("01_in_range").input
        return screens.mapValues { it.value.input } + mapOf(
            "eat_low_paused" to screens.getValue("03b_low_carbs_required").input.copy(eatReminder = true, eatReminderStartedAt = base.now - 5 * min, eatReminderEndsAt = base.now + 10 * min, tirSetting = true, tir24h = 81),
            "eat_flat_tir" to base.copy(eatReminder = true, eatReminderStartedAt = base.now - 5 * min, eatReminderEndsAt = base.now + 10 * min, bgQuality = BgQuality.FLAT, tirSetting = true, tir24h = 81),
            "carbs_needed" to base.copy(carbsReq = 7, tirSetting = true, tir24h = 81)
        )
    }

    @Test
    fun `invariant - every fixture and every dismissal set - only the slot changes, never the hero, the light, the locks, the facts or Insulin`() {
        val bad = mutableListOf<String>()
        inputs().forEach { (name, start) ->
            val s0 = CalmStateMapper.map(start)
            var i = start
            var step = 0
            while (step < 8) {
                i = dismissShown(i) ?: break
                step++
                val s = CalmStateMapper.map(i)
                val carbs = i.carbsAck != null
                val where = "$name after $step dismissal(s) (${i.dismissals.keys + listOfNotNull(RowDismiss.Kind.CARBS.takeIf { carbs })})"
                if (s.hero != s0.hero) bad += "$where: hero"
                if (s.meta != s0.meta) bad += "$where: meta"
                if (s.facts != s0.facts) bad += "$where: facts"
                if (s.insulin != s0.insulin) bad += "$where: Insulin"
                if (s.target != s0.target) bad += "$where: target"
                if (s.capsule != s0.capsule) bad += "$where: row 1"
                if (s.banner != s0.banner) bad += "$where: banner"
                if (s.rowStates != s0.rowStates) bad += "$where: row states"
                if (SheetGuard.states(s) != SheetGuard.states(s0)) bad += "$where: SheetGuard ${SheetGuard.states(s)} vs ${SheetGuard.states(s0)}"
                if (CalmLight.lit(s) != CalmLight.lit(s0)) bad += "$where: light"
                if (!carbs) {
                    if (s.rawContext != s0.rawContext) bad += "$where: raw row"
                    if (CalmLight.out(s) != CalmLight.out(s0)) bad += "$where: light reason ${CalmLight.out(s)} vs ${CalmLight.out(s0)}"
                    if (FactsReveal.Safety.of(s) != FactsReveal.Safety.of(s0)) bad += "$where: the facts card's safety folds"
                    if (s.notesCount != s0.notesCount) bad += "$where: notes"
                }
                // the loop line: the same, except a mode row's line, which moves under the number while its row is hidden
                if (s.loopLine !is LoopLine.Mode && s0.loopLine !is LoopLine.Mode && s.loopLine != s0.loopLine) bad += "$where: loop line ${s.loopLine} vs ${s0.loopLine}"
                if (s.context != null && RowDismiss.kindOf(s.context) in i.dismissals.keys) bad += "$where: a hidden kind is shown"
            }
        }
        assertWithMessage("dismissals change only the slot").that(bad).isEmpty()
    }

    @Test
    fun `every swipeable kind is covered by the invariant's states`() {
        val kinds = mutableSetOf<RowDismiss.Kind>()
        inputs().values.forEach { start ->
            var i = start
            repeat(8) {
                val row = CalmStateMapper.map(i).context
                RowDismiss.kindOf(row)?.let { kinds += it }
                i = dismissShown(i) ?: return@forEach
            }
        }
        assertThat(kinds).containsExactlyElementsIn(RowDismiss.Kind.entries)
    }

    @Test
    fun `a hidden LOW - its foot line moves from the row to under the number, the hero stays red`() {
        val i = screens.getValue("03b_low_carbs_required").input
        val s0 = CalmStateMapper.map(i)
        assertThat(s0.loopLine).isNotNull()
        assertThat(CalmQuiet.linePlace(s0)).isEqualTo(CalmQuiet.LinePlace.IN_ROW)
        val hidden = CalmStateMapper.map(dismissShown(i)!!)
        assertThat(hidden.context).isNull()
        assertThat(hidden.rawContext).isInstanceOf(ContextRow.Low::class.java)
        assertThat(CalmQuiet.linePlace(hidden)).isEqualTo(CalmQuiet.LinePlace.UNDER_HERO)
        assertThat(hidden.hero).isEqualTo(s0.hero)
        assertThat(hidden.hidden.map { it.name }).containsExactly(RowDismiss.Name.LOW)
    }

    @Test
    fun `a hidden mode row - its line shows under the number (Loop paused by you until), it never vanishes`() {
        val i = screens.getValue("05b_loop_paused").input
        val s0 = CalmStateMapper.map(i)
        assertThat(s0.context).isInstanceOf(ContextRow.Paused::class.java)
        val hidden = CalmStateMapper.map(dismissShown(i)!!)
        assertThat(hidden.context).isNull()
        assertThat(hidden.loopLine).isEqualTo(LoopLine.Mode(s0.context as ContextRow.ModeRow))
        assertThat(CalmQuiet.linePlace(hidden)).isEqualTo(CalmQuiet.LinePlace.UNDER_HERO)
    }

    @Test
    fun `CalmTimers - the next redraw is the earliest return time of any dismissal`() {
        val base = screens.getValue("01h_in_range_24h").input
        val d = RowDismiss.dismiss(ContextRow.InRange24h(87), RowDismiss.Now.of(base))!!
        val i = base.copy(dismissals = mapOf(d.kind to d))
        assertThat(CalmTimers.thresholds(i)).contains(base.now + RowDismiss.IN_RANGE_HOLD_MS)
        val low = screens.getValue("03b_low_carbs_required").input
        val l = RowDismiss.dismiss(CalmStateMapper.map(low).context!!, RowDismiss.Now.of(low))!!
        val li = low.copy(dismissals = mapOf(l.kind to l))
        assertThat(CalmTimers.next(li, low.now)).isAtMost(low.now + RowDismiss.LOW_HOLD_MS)
        assertThat(CalmTimers.thresholds(li)).contains(low.now + RowDismiss.LOW_HOLD_MS)
    }
}
