package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import app.aaps.kusi.widget.WidgetLogic
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * The Insulin button's availability (design §4.6): normal, "AAPS dialogs only" or locked with a reason. The button only
 * opens the stock dialogs, which check again by themselves; still, it is never looser than the kusi widget's
 * quick-bolus lock ([WidgetLogic.bolusBlock]): whatever that blocks is never Normal here.
 */
class InsulinAvailabilityTest {

    private val now = 1_800_000_000_000L
    private val min = 60_000L

    private fun input(
        aps: Boolean = true,
        viewingOnly: Boolean = false,
        bg: Double? = 128.0,
        bgAge: Long = 1,
        trend: TrendArrow? = TrendArrow.FLAT,
        mode: RM.Mode? = RM.Mode.CLOSED_LOOP,
        loopAge: Long? = 1,
        appInitialized: Boolean = true,
        pumpInitialized: Boolean = true,
        bolusInQueue: Boolean = false,
        pumpSuspended: Boolean = false,
        bolus: RunningBolus? = null,
        lastBolusAgeSec: Long? = 42 * 60,
        insulinAllowed: Boolean = true,
        patchPump: Boolean = true,
        notes: List<Note> = emptyList()
    ) = CalmInput(
        now = now,
        aps = aps,
        viewingOnly = viewingOnly,
        bgMgdl = bg,
        bgTimestamp = bg?.let { now - bgAge * min },
        trend = trend,
        mode = mode,
        pumpSuspended = pumpSuspended,
        lastLoopRun = loopAge?.let { now - it * min },
        appInitialized = appInitialized,
        pumpInitialized = pumpInitialized,
        bolusInQueue = bolusInQueue,
        lastBolus = lastBolusAgeSec?.let { LastBolus(1.0, now - it * 1000) },
        bolus = bolus,
        insulinAllowed = insulinAllowed,
        patchPump = patchPump,
        notes = notes
    )

    private fun of(i: CalmInput) = CalmStateMapper.map(i).insulin
    private fun locked(r: InsulinLock) = InsulinAvailability.Locked(r)
    private fun dialogs(r: DialogsOnlyReason) = InsulinAvailability.DialogsOnly(r)

    @Test
    fun `calm in range on the master is normal`() {
        assertThat(of(input())).isEqualTo(InsulinAvailability.Normal)
    }

    @Test
    fun `the locks, each with its reason`() {
        assertThat(of(input(insulinAllowed = false))).isEqualTo(locked(InsulinLock.NOT_ALLOWED))
        assertThat(of(input(appInitialized = false))).isEqualTo(locked(InsulinLock.STARTING))
        assertThat(of(input(bolus = RunningBolus(1.0, 0.2, 20, smb = false)))).isEqualTo(locked(InsulinLock.BOLUS_RUNNING))
        assertThat(of(input(bolusInQueue = true))).isEqualTo(locked(InsulinLock.BOLUS_RUNNING))
        // a suspension (no fault notification) is its own lock, not "Change the pod" (review of steps 1–5)
        assertThat(of(input(pumpSuspended = true, mode = RM.Mode.SUSPENDED_BY_PUMP))).isEqualTo(locked(InsulinLock.POD_SUSPENDED))
        assertThat(of(input(pumpSuspended = true))).isEqualTo(locked(InsulinLock.POD_SUSPENDED))
        assertThat(of(input(notes = listOf(Note(NotificationId.OMNIPOD_POD_FAULT, NotificationLevel.URGENT, "x", now)))))
            .isEqualTo(locked(InsulinLock.POD_FAULT))
        assertThat(of(input(pumpSuspended = true, mode = RM.Mode.SUSPENDED_BY_PUMP, notes = listOf(Note(NotificationId.OMNIPOD_POD_FAULT, NotificationLevel.URGENT, "x", now)))))
            .isEqualTo(locked(InsulinLock.POD_FAULT))
        assertThat(of(input(mode = RM.Mode.DISCONNECTED_PUMP))).isEqualTo(locked(InsulinLock.DISCONNECTED))
        assertThat(of(input(pumpInitialized = false))).isEqualTo(locked(InsulinLock.NO_POD))
        assertThat(of(input(pumpInitialized = false, patchPump = false))).isEqualTo(locked(InsulinLock.PUMP_NOT_READY))
        assertThat(of(input(mode = RM.Mode.SUPER_BOLUS))).isEqualTo(locked(InsulinLock.SUPER_BOLUS))
        assertThat(of(input(mode = RM.Mode.SUSPENDED_BY_DST))).isEqualTo(locked(InsulinLock.CLOCK_CHANGE))
        assertThat(of(input(bg = 65.0))).isEqualTo(locked(InsulinLock.LOW))
        assertThat(of(input(bg = 50.0, trend = TrendArrow.SINGLE_DOWN))).isEqualTo(locked(InsulinLock.LOW))
        assertThat(of(input(lastBolusAgeSec = 20))).isEqualTo(locked(InsulinLock.JUST_GIVEN))
    }

    @Test
    fun `a stale low keeps the low lock`() {
        assertThat(of(input(bg = 65.0, bgAge = 20))).isEqualTo(locked(InsulinLock.LOW))
    }

    @Test
    fun `AAPS dialogs only, each with its reason`() {
        assertThat(of(input(aps = false))).isEqualTo(dialogs(DialogsOnlyReason.CLIENT))
        assertThat(of(input(mode = RM.Mode.SUSPENDED_BY_USER))).isEqualTo(dialogs(DialogsOnlyReason.PAUSED))
        assertThat(of(input(bgAge = 13))).isEqualTo(dialogs(DialogsOnlyReason.GLUCOSE_OLD))
        assertThat(of(input(bg = null))).isEqualTo(dialogs(DialogsOnlyReason.GLUCOSE_OLD))
        assertThat(of(input(loopAge = 16))).isEqualTo(dialogs(DialogsOnlyReason.LOOP_LATE))
        assertThat(of(input(loopAge = null))).isEqualTo(dialogs(DialogsOnlyReason.LOOP_LATE))
    }

    @Test
    fun `fixer MF5 - a bolus that ended without a stored record locks the button until the pod confirms`() {
        // ended 10 s ago, the newest stored bolus is the one from 42 min ago: no record of this one yet
        val waiting = input().copy(bolusEnd = BolusEnd(1.0, stopped = false, startedAt = now - 30_000L, endedAt = now - 10_000L))
        assertThat(of(waiting)).isEqualTo(locked(InsulinLock.WAITING_FOR_POD))
        // the record arrives: the usual "just given" lock, no longer "waiting"
        val stored = waiting.copy(lastBolus = LastBolus(1.0, now - 20_000L))
        assertThat(of(stored)).isEqualTo(locked(InsulinLock.JUST_GIVEN))
        // a running bolus still wins
        assertThat(of(waiting.copy(bolusInQueue = true))).isEqualTo(locked(InsulinLock.BOLUS_RUNNING))
    }

    @Test
    fun `fixer S9 - pump not reached and doubtful glucose readings give AAPS dialogs only, never Normal`() {
        val unreachable = input(notes = listOf(Note(NotificationId.PUMP_UNREACHABLE, NotificationLevel.URGENT, "x", now - 4 * min)))
        assertThat(of(unreachable)).isEqualTo(dialogs(DialogsOnlyReason.PUMP_NOT_REACHED))
        // re-panel 1603: flat readings have their own reason, named on the button ("Fingerstick first")
        assertThat(of(input().copy(bgQuality = BgQuality.FLAT))).isEqualTo(dialogs(DialogsOnlyReason.BG_FROZEN))
        assertThat(of(input().copy(bgQuality = BgQuality.DOUBLED))).isEqualTo(dialogs(DialogsOnlyReason.BG_QUALITY))
        // pump not reached stays AAPS dialogs only, never locked: §4.6's "pump not ready" is the driver not initialized
        assertThat(of(unreachable.copy(pumpInitialized = false))).isEqualTo(locked(InsulinLock.NO_POD))
        // the older reasons keep their precedence
        assertThat(of(input(loopAge = 16).copy(bgQuality = BgQuality.FLAT))).isEqualTo(dialogs(DialogsOnlyReason.LOOP_LATE))
    }

    @Test
    fun `a client without a paired master only views, a paired client gets the dialogs`() {
        assertThat(of(input(aps = false, viewingOnly = true))).isEqualTo(InsulinAvailability.ViewingOnly)
        assertThat(of(input(aps = false, viewingOnly = false))).isEqualTo(dialogs(DialogsOnlyReason.CLIENT))
        // a role that does not allow the insulin dialogs locks, also on a client
        assertThat(of(input(aps = false, insulinAllowed = false))).isEqualTo(locked(InsulinLock.NOT_ALLOWED))
    }

    @Test
    fun `a lock wins over AAPS dialogs only`() {
        // paused + low: the low lock is named, not the pause
        assertThat(of(input(mode = RM.Mode.SUSPENDED_BY_USER, bg = 65.0))).isEqualTo(locked(InsulinLock.LOW))
        // old glucose + bolus running
        assertThat(of(input(bgAge = 20, bolusInQueue = true))).isEqualTo(locked(InsulinLock.BOLUS_RUNNING))
    }

    @Test
    fun `just bolused is shown from 1 to 15 min after a manual bolus`() {
        fun jb(ageSec: Long) = CalmStateMapper.map(input(lastBolusAgeSec = ageSec)).justBolused
        assertThat(jb(30)).isNull()
        assertThat(jb(60)).isNotNull()
        assertThat(jb(14 * 60 + 59)).isNotNull()
        assertThat(jb(15 * 60)).isNull()
        assertThat(jb(42 * 60)).isNull()
    }

    /**
     * The property: over a grid of inputs, whenever the widget's quick-bolus lock blocks, the Insulin button is not
     * Normal. And Normal only ever comes with fresh in-range-or-high glucose, a running loop and an idle pump.
     */
    @Test
    fun `never looser than the widget lock`() {
        var checked = 0
        var normal = 0
        val bgs = listOf<Double?>(null, 40.0, 54.0, 60.0, WidgetLogic.LOW_MGDL - 0.1, WidgetLogic.LOW_MGDL, 128.0, 200.0, 300.0)
        val modes = listOf<RM.Mode?>(null) + RM.Mode.entries
        for (aps in listOf(true, false))
            for (bg in bgs)
                for (bgAge in listOf(0L, 11L, 12L, 25L, 40L))
                    for (mode in modes)
                        for (loopAge in listOf<Long?>(null, 1L, 14L, 15L))
                            for (appInit in listOf(true, false))
                                for (pumpInit in listOf(true, false))
                                    for (queue in listOf(false, true))
                                        for (suspended in listOf(false, true))
                                            for (lastBolus in listOf<Long?>(null, 10L, 59L, 60L, 600L)) {
                                                val i = input(
                                                    aps = aps, bg = bg, bgAge = bgAge, mode = mode, loopAge = loopAge, appInitialized = appInit,
                                                    pumpInitialized = pumpInit, bolusInQueue = queue, pumpSuspended = suspended, lastBolusAgeSec = lastBolus
                                                )
                                                val a = of(i)
                                                val block = WidgetLogic.bolusBlock(InsulinRules.bolusInput(i))
                                                if (block != null) assertThat(a).isNotEqualTo(InsulinAvailability.Normal)
                                                if (a == InsulinAvailability.Normal) {
                                                    normal++
                                                    assertThat(aps).isTrue()
                                                    assertThat(bg).isNotNull()
                                                    assertThat(bg!!).isAtLeast(WidgetLogic.LOW_MGDL)
                                                    assertThat(bgAge).isLessThan(12)
                                                    assertThat(loopAge).isNotNull()
                                                    assertThat(queue || suspended || !appInit || !pumpInit).isFalse()
                                                }
                                                checked++
                                            }
        assertThat(checked).isGreaterThan(100_000)
        assertThat(normal).isGreaterThan(0)
    }

    @Test
    fun `the widget input is built from the same snapshot`() {
        val i = input(mode = RM.Mode.SUSPENDED_BY_USER, bolus = RunningBolus(1.0, 0.1, 10, smb = false), lastBolusAgeSec = 30)
        val w = InsulinRules.bolusInput(i)
        assertThat(w.suspended).isTrue()
        assertThat(w.bolusInQueue).isTrue()
        assertThat(w.lastBolusAt).isEqualTo(now - 30_000)
        assertThat(w.bgMgdl).isEqualTo(128.0)
    }
}
