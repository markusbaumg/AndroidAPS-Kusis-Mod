package app.aaps.wear.interaction.actions

import app.aaps.wear.interaction.actions.QuickBolusPicker.Block
import app.aaps.wear.interaction.actions.QuickBolusPicker.Low
import app.aaps.wear.interaction.actions.QuickBolusPicker.Phase
import app.aaps.wear.interaction.actions.QuickBolusPicker.TapResult
import app.aaps.wear.interaction.actions.QuickBolusPicker.Tick
import app.aaps.wear.interaction.actions.QuickBolusPicker.Why
import app.aaps.wear.watchfaces.common.BolusRequestGuard
import app.aaps.wear.watchfaces.common.BolusRequestGuard.Reason
import app.aaps.wear.watchfaces.common.BolusRequestGuard.State
import app.aaps.wear.watchfaces.common.BolusRequestGuard.TapResult as FaceTap
import app.aaps.wear.watchfaces.common.BolusRequestPrefs
import app.aaps.wear.watchfaces.common.FaceState
import app.aaps.wear.watchfaces.common.PhoneReach
import app.aaps.wear.watchfaces.orbit.OrbitFaceLogic
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.Locale

/** The quick-bolus picker's state machine (Orbit "Auswahl" mode). */
class QuickBolusPickerTest {

    private var now = 1_000_000_000_000L
    private lateinit var store: BolusRequestGuard.MemoryStore
    private lateinit var guard: BolusRequestGuard
    private val two = BolusRequestPrefs.pickerAmounts(false)
    private val three = BolusRequestPrefs.pickerAmounts(true)

    @BeforeEach fun setUp() {
        now = 1_000_000_000_000L
        store = BolusRequestGuard.MemoryStore()
        guard = BolusRequestGuard(clock = { now }, store = store)
    }

    private fun input(
        amounts: List<Double> = three, maxBolus: Double = 2.0, prefOn: Boolean = true, wearControl: Boolean = true,
        lastPhone: Long = now - 30_000L, bgTime: Long = now - 60_000L, firstStart: Boolean = false
    ) = BolusRequestGuard.Input(
        prefOn = prefOn, ambient = false, wearControl = wearControl, amount = amounts.min(), maxBolus = maxBolus,
        lastPhoneMessage = lastPhone, bgTimeStamp = bgTime, firstStart = firstStart, allowedAmounts = amounts
    )

    private fun snap(block: Block = Block.NONE, amounts: List<Double> = three, maxBolus: Double = 2.0, bgTime: Long = now - 60_000L, low: Low = Low.NONE) =
        QuickBolusPicker.Snapshot(input(amounts, maxBolus, bgTime = bgTime), block, low)

    /** Opened, the phone answered "reachable" after opening, input lock over. */
    private fun ready(amounts: List<Double> = three): QuickBolusPicker {
        val p = QuickBolusPicker({ now }, guard, amounts)
        now += 50
        guard.onReachAnswer(true)
        now += QuickBolusPicker.INPUT_LOCK_MS
        return p
    }

    @Test fun constants() {
        assertThat(QuickBolusPicker.INPUT_LOCK_MS).isEqualTo(600L)
        assertThat(QuickBolusPicker.IDLE_MS).isEqualTo(10_000L)
        assertThat(QuickBolusPicker.ANSWER_TIMEOUT_MS).isEqualTo(10_000L)
    }

    @Test fun twoOrThreeAmountsNothingPreselected() {
        val p2 = ready(two)
        val s2 = p2.screen(snap(amounts = two))
        assertThat(s2.buttons.map { it.amount }).containsExactly(0.5, 1.0).inOrder()
        assertThat(s2.buttons.all { it.enabled }).isTrue()
        assertThat(s2.sentAmount).isNull()
        assertThat(s2.phase).isEqualTo(Phase.CHOOSING)
        val s3 = ready(three).screen(snap())
        assertThat(s3.buttons.map { it.amount }).containsExactly(0.5, 1.0, 1.5).inOrder()
        assertThat(s3.why).isEqualTo(Why.NONE)
    }

    @Test fun inputLockedFor600ms() {
        val p = QuickBolusPicker({ now }, guard, three)
        now += 1
        guard.onReachAnswer(true)
        assertThat(p.screen(snap()).inputLocked).isTrue()
        now += 400
        assertThat(p.onAmountTap(0.5, snap())).isEqualTo(TapResult.Ignored)
        assertThat(p.onClose()).isFalse()
        assertThat(store.lastSentAt).isEqualTo(0L)
        now = p.openedAt + 599
        assertThat(p.onAmountTap(0.5, snap())).isEqualTo(TapResult.Ignored)
        now = p.openedAt + 600
        assertThat(p.inputLocked()).isFalse()
        assertThat(p.onAmountTap(0.5, snap())).isEqualTo(TapResult.Send(0.5))
    }

    @Test fun lockFromShownIsLockedUntilShownThen600ms() {
        val p = QuickBolusPicker({ now }, guard, three, lockFromShown = true)
        now += 50
        guard.onReachAnswer(true)
        // long after construction, but not on screen yet: still locked, nothing counts
        now = p.openedAt + 2_000
        assertThat(p.lockStart).isNull()
        assertThat(p.inputLocked()).isTrue()
        assertThat(p.screen(snap()).inputLocked).isTrue()
        assertThat(p.onAmountTap(0.5, snap())).isEqualTo(TapResult.Ignored)
        assertThat(p.onClose()).isFalse()
        // first frame: the lock runs 600 ms from now
        assertThat(p.onShown()).isTrue()
        val shownAt = now
        now = shownAt + 599
        assertThat(p.onAmountTap(0.5, snap())).isEqualTo(TapResult.Ignored)
        assertThat(store.lastSentAt).isEqualTo(0L)
        now = shownAt + 600
        assertThat(p.inputLocked()).isFalse()
        assertThat(p.onAmountTap(0.5, snap())).isEqualTo(TapResult.Send(0.5))
    }

    @Test fun laterShownSignalRestartsTheLockOnlyWhileItRuns() {
        val p = QuickBolusPicker({ now }, guard, three, lockFromShown = true)
        now += 50
        guard.onReachAnswer(true)
        assertThat(p.onShown()).isTrue() // first frame
        now += 300
        assertThat(p.onShown()).isTrue() // open animation done 300 ms later: lock runs 600 ms from here
        val animDone = now
        now = animDone + 599
        assertThat(p.inputLocked()).isTrue()
        assertThat(p.onAmountTap(0.5, snap())).isEqualTo(TapResult.Ignored)
        now = animDone + 600
        assertThat(p.inputLocked()).isFalse()
        // a late signal after the lock never locks a usable picker again
        now += 1_000
        assertThat(p.onShown()).isFalse()
        assertThat(p.inputLocked()).isFalse()
    }

    @Test fun withoutLockFromShownOnShownChangesNothing() {
        val p = QuickBolusPicker({ now }, guard, three)
        assertThat(p.lockStart).isEqualTo(p.openedAt)
        now += 100
        assertThat(p.onShown()).isFalse()
        assertThat(p.lockStart).isEqualTo(p.openedAt)
    }

    @Test fun neverShownClosesOnIdle() {
        val p = QuickBolusPicker({ now }, guard, three, lockFromShown = true)
        now += QuickBolusPicker.IDLE_MS
        assertThat(p.tick()).isEqualTo(Tick.CLOSE)
    }

    @Test fun clockSetBackKeepsTheLock() {
        val p = QuickBolusPicker({ now }, guard, three)
        now -= 5_000
        assertThat(p.inputLocked()).isTrue()
    }

    @Test fun recheckOnEveryTap() {
        val p = ready()
        assertThat(p.screen(snap()).buttons.all { it.enabled }).isTrue()
        // data went stale while the picker was open: the tap re-checks and refuses
        val stale = snap(bgTime = now - 13 * 60_000L)
        assertThat(p.screen(stale).why).isEqualTo(Why.STALE)
        assertThat(p.onAmountTap(1.0, stale)).isEqualTo(TapResult.Refused(Why.STALE))
        // phone lost
        guard.onReachAnswer(false)
        assertThat(p.onAmountTap(1.0, snap())).isEqualTo(TapResult.Refused(Why.NO_PHONE))
        assertThat(store.lastSentAt).isEqualTo(0L)
        assertThat(p.phase).isEqualTo(Phase.CHOOSING)
    }

    @Test fun needsAReachableAnswerSinceOpening() {
        guard.onReachAnswer(true) // an answer from before the picker opened
        now += 10
        val p = QuickBolusPicker({ now }, guard, three)
        now += 700
        assertThat(p.screen(snap()).why).isEqualTo(Why.CHECKING_PHONE)
        assertThat(p.onAmountTap(0.5, snap())).isEqualTo(TapResult.Refused(Why.CHECKING_PHONE))
        guard.onReachAnswer(true)
        now += 1
        assertThat(p.onAmountTap(0.5, snap())).isEqualTo(TapResult.Send(0.5))
    }

    @Test fun unknownReachabilityIsChecking() {
        val p = QuickBolusPicker({ now }, guard, three)
        now += 700
        assertThat(p.screen(snap()).why).isEqualTo(Why.CHECKING_PHONE)
        guard.onReachAnswer(false)
        assertThat(p.screen(snap()).why).isEqualTo(Why.NO_PHONE)
    }

    @Test fun reachAnswerOlderThan10sNoLongerCounts() {
        val p = ready()
        now += BolusRequestGuard.REACH_ANSWER_FRESH_MS + 1
        p.onTouch()
        assertThat(p.screen(snap()).why).isEqualTo(Why.CHECKING_PHONE)
        assertThat(p.onAmountTap(0.5, snap())).isInstanceOf(TapResult.Refused::class.java)
    }

    @Test fun amountsAboveMaxBolusAreGreyedEachOnItsOwn() {
        val p = ready()
        val s = p.screen(snap(maxBolus = 1.0))
        assertThat(s.buttons.map { it.enabled }).containsExactly(true, true, false).inOrder()
        assertThat(s.buttons.map { it.overMax }).containsExactly(false, false, true).inOrder()
        assertThat(s.overMaxAmount).isEqualTo(1.5)
        assertThat(s.why).isEqualTo(Why.NONE)
        assertThat(p.onAmountTap(1.5, snap(maxBolus = 1.0))).isEqualTo(TapResult.Refused(Why.NONE, overMax = true))
        assertThat(store.lastSentAt).isEqualTo(0L)
        assertThat(p.onAmountTap(1.0, snap(maxBolus = 1.0))).isEqualTo(TapResult.Send(1.0))
    }

    @Test fun maxBolusBelowEveryAmount() {
        val s = ready().screen(snap(maxBolus = 0.3))
        assertThat(s.buttons.none { it.enabled }).isTrue()
        assertThat(s.buttons.all { it.overMax }).isTrue()
    }

    @Test fun unknownMaxBolusTurnsAllOff() {
        val p = ready()
        val s = p.screen(snap(maxBolus = Double.NaN))
        assertThat(s.why).isEqualTo(Why.NO_MAX_BOLUS)
        assertThat(s.buttons.none { it.enabled }).isTrue()
        assertThat(s.maxBolus.isNaN()).isTrue()
    }

    @Test fun fastFallBlocksEverything() {
        val p = ready()
        val s = p.screen(snap(block = Block.FALLING_FAST))
        assertThat(s.why).isEqualTo(Why.FALLING_FAST)
        assertThat(s.buttons.none { it.enabled }).isTrue()
        assertThat(p.onAmountTap(0.5, snap(block = Block.FALLING_FAST))).isEqualTo(TapResult.Refused(Why.FALLING_FAST))
        assertThat(store.lastSentAt).isEqualTo(0L)
    }

    // ------------------------------------------------------------------ KUSI HW07: no lock in a low, a warning instead

    /**
     * Owner, 30 Nov 2026 ("do not lock the insulin button when you're low", Q5 "Ja, überall gleich"): in LOW and URGENT
     * LOW every amount stays usable and the screen carries the low for the warning line. One tap is still exactly one
     * request (ActionBolusPreCheck), the phone checks it and the watch's confirm screen must be accepted; nothing more is
     * sent.
     */
    @Test fun aLowWarnsAndKeepsEveryAmountWithOneRequestToConfirm() {
        for (low in listOf(Low.LOW, Low.URGENT_LOW)) {
            store.lastSentAt = 0L
            val p = ready()
            val s = p.screen(snap(low = low))
            assertThat(s.why).isEqualTo(Why.NONE)
            assertThat(s.low).isEqualTo(low)
            assertThat(s.buttons.all { it.enabled }).isTrue()
            assertThat(p.onAmountTap(1.0, snap(low = low))).isEqualTo(TapResult.Send(1.0))
            assertThat(p.phase).isEqualTo(Phase.WAITING)
            assertThat(store.lastSentAt).isEqualTo(now)
            // a request, not a dose: every later tap is ignored, the phone's confirm screen decides
            now += 100
            for (a in three) assertThat(p.onAmountTap(a, snap(low = low))).isEqualTo(TapResult.Ignored)
            assertThat(p.screen(snap(low = low)).buttons.none { it.enabled }).isTrue()
            now += BolusRequestGuard.PENDING_MS
        }
    }

    @Test fun lowFromBg() {
        val flat = "→"
        assertThat(QuickBolusPicker.low(65.0, -1, flat, -1.0, 1)).isEqualTo(Low.LOW)
        assertThat(QuickBolusPicker.low(65.0, -1, "↓", -5.0, 1)).isEqualTo(Low.LOW)
        // urgent: under 54 mg/dL, the sensor's LOW sentinel, or a low that falls fast (as the faces)
        assertThat(QuickBolusPicker.low(50.0, -1, flat, -2.0, 1)).isEqualTo(Low.URGENT_LOW)
        assertThat(QuickBolusPicker.low(39.0, -1, "", 0.0, 1)).isEqualTo(Low.URGENT_LOW)
        assertThat(QuickBolusPicker.low(65.0, -1, "⇊", -12.0, 1)).isEqualTo(Low.URGENT_LOW)
        // in range, high, falling fast in range, no reading
        assertThat(QuickBolusPicker.low(150.0, 0, flat, 1.0, 1)).isEqualTo(Low.NONE)
        assertThat(QuickBolusPicker.low(250.0, 1, "↗", 5.0, 1)).isEqualTo(Low.NONE)
        assertThat(QuickBolusPicker.low(150.0, 0, "⇊", -12.0, 1)).isEqualTo(Low.NONE)
        assertThat(QuickBolusPicker.low(0.0, 0, "", null, null)).isEqualTo(Low.NONE)
        // any age, as the old LOW block (old data is the guard's STALE lock anyway)
        assertThat(QuickBolusPicker.low(65.0, -1, flat, 0.0, 20)).isEqualTo(Low.LOW)
        assertThat(QuickBolusPicker.low(39.0, -1, "", 0.0, 13)).isEqualTo(Low.URGENT_LOW)
    }

    @Test fun blockFromBg() {
        val arrowFlat = "→"
        // a low is no block any more (KUSI HW07)
        assertThat(QuickBolusPicker.block(50.0, -1, arrowFlat, -2.0, 1)).isEqualTo(Block.NONE)
        assertThat(QuickBolusPicker.block(65.0, -1, arrowFlat, -1.0, 1)).isEqualTo(Block.NONE)
        assertThat(QuickBolusPicker.block(39.0, -1, "", 0.0, 1)).isEqualTo(Block.NONE)
        // falling fast at any level, a low included (it was blocked as LOW before: still blocked)
        assertThat(QuickBolusPicker.block(150.0, 0, "⇊", -12.0, 1)).isEqualTo(Block.FALLING_FAST)
        assertThat(QuickBolusPicker.block(150.0, 0, "↘", -20.0, 1)).isEqualTo(Block.FALLING_FAST)
        assertThat(QuickBolusPicker.block(65.0, -1, "⇊", -12.0, 1)).isEqualTo(Block.FALLING_FAST)
        assertThat(QuickBolusPicker.block(50.0, -1, "↓", -20.0, 1)).isEqualTo(Block.FALLING_FAST)
        // in range, high
        assertThat(QuickBolusPicker.block(150.0, 0, arrowFlat, 1.0, 1)).isEqualTo(Block.NONE)
        assertThat(QuickBolusPicker.block(250.0, 1, "↗", 5.0, 1)).isEqualTo(Block.NONE)
        // the fall block never depends on the age (the guard's STALE wins in why(), so this is only stricter)
        assertThat(QuickBolusPicker.block(150.0, 0, "⇊", -12.0, 12)).isEqualTo(Block.FALLING_FAST)
        // no reading at all: nothing to block on (the guard's STALE)
        assertThat(QuickBolusPicker.block(0.0, 0, "", null, null)).isEqualTo(Block.NONE)
    }

    @Test fun aLowAtTheStaleBoundaryWarnsThenTheStaleLockTakesOver() {
        val p = ready()
        // exactly 12:00.000 old: the guard still accepts the reading for this millisecond; a low no longer blocks
        val bgTime = now - BolusRequestGuard.DATA_FRESH_MS
        val at = QuickBolusPicker.Snapshot(input(bgTime = bgTime), QuickBolusPicker.block(50.0, -1, "→", 0.0, 12), QuickBolusPicker.low(50.0, -1, "→", 0.0, 12))
        assertThat(p.screen(at).why).isEqualTo(Why.NONE)
        assertThat(p.screen(at).low).isEqualTo(Low.URGENT_LOW)
        // one millisecond older: old data locks, as for any old reading (a stale low is not looser than a stale in-range one)
        val older = at.copy(input = input(bgTime = bgTime - 1))
        assertThat(p.screen(older).why).isEqualTo(Why.STALE)
        assertThat(p.screen(older).buttons.none { it.enabled }).isTrue()
    }

    // every lock that is not a low still locks in a low (one test each)

    private fun inLow(low: Low = Low.LOW, block: Block = Block.NONE, input: BolusRequestGuard.Input = input()) = QuickBolusPicker.Snapshot(input, block, low)

    private fun assertLockedInLow(p: QuickBolusPicker, s: QuickBolusPicker.Snapshot, why: Why) {
        for (low in listOf(Low.LOW, Low.URGENT_LOW)) {
            val lowSnap = s.copy(low = low)
            val screen = p.screen(lowSnap)
            assertThat(screen.why).isEqualTo(why)
            assertThat(screen.buttons.none { it.enabled }).isTrue()
            assertThat(p.onAmountTap(0.5, lowSnap)).isEqualTo(TapResult.Refused(why))
        }
        assertThat(p.phase).isEqualTo(Phase.CHOOSING)
    }

    @Test fun inALowFallingFastStillLocks() {
        val p = ready()
        assertLockedInLow(p, inLow(block = Block.FALLING_FAST), Why.FALLING_FAST)
        // the real reading: a low with a double arrow is URGENT LOW and falling fast
        val bg = Triple(65.0, -1L, "⇊")
        assertThat(QuickBolusPicker.block(bg.first, bg.second, bg.third, -12.0, 1)).isEqualTo(Block.FALLING_FAST)
        assertThat(QuickBolusPicker.low(bg.first, bg.second, bg.third, -12.0, 1)).isEqualTo(Low.URGENT_LOW)
        assertThat(store.lastSentAt).isEqualTo(0L)
    }

    @Test fun inALowOldDataStillLocks() = assertLockedInLow(ready(), inLow(input = input(bgTime = now - 13 * 60_000L)), Why.STALE)

    @Test fun inALowNoPhoneStillLocks() {
        val p = ready()
        guard.onReachAnswer(false)
        assertLockedInLow(p, inLow(), Why.NO_PHONE)
    }

    @Test fun inALowCheckingThePhoneStillLocks() {
        val p = QuickBolusPicker({ now }, guard, three)
        now += 700
        assertLockedInLow(p, inLow(), Why.CHECKING_PHONE)
    }

    @Test fun inALowPendingRequestStillLocks() {
        store.lastSentAt = now - 5_000
        assertLockedInLow(ready(), inLow(), Why.PENDING)
    }

    @Test fun inALowUnknownMaxBolusStillLocks() = assertLockedInLow(ready(), inLow(input = input(maxBolus = Double.NaN)), Why.NO_MAX_BOLUS)

    @Test fun inALowSwitchedOffStillLocks() = assertLockedInLow(ready(), inLow(input = input(prefOn = false)), Why.OFF)

    @Test fun inALowFirstStartStillLocks() = assertLockedInLow(ready(), inLow(input = input(firstStart = true)), Why.OFF)

    @Test fun inALowWearControlOffStillLocks() = assertLockedInLow(ready(), inLow(input = input(wearControl = false)), Why.NO_WEAR_CONTROL)

    @Test fun inALowAnAmountAboveMaxBolusStillLocks() {
        val p = ready()
        val s = p.screen(snap(maxBolus = 1.0, low = Low.URGENT_LOW))
        assertThat(s.buttons.map { it.enabled }).containsExactly(true, true, false).inOrder()
        assertThat(p.onAmountTap(1.5, snap(maxBolus = 1.0, low = Low.URGENT_LOW))).isEqualTo(TapResult.Refused(Why.NONE, overMax = true))
        assertThat(store.lastSentAt).isEqualTo(0L)
    }

    @Test fun inALowTheInputLockStillHolds() {
        val p = QuickBolusPicker({ now }, guard, three)
        now += 1
        guard.onReachAnswer(true)
        assertThat(p.onAmountTap(0.5, snap(low = Low.LOW))).isEqualTo(TapResult.Ignored)
        assertThat(store.lastSentAt).isEqualTo(0L)
    }

    /** The picker before KUSI HW07 (base 7d032317ab), kept here only to compare: its BG block and its why(). */
    private enum class OldBlock { NONE, LOW, FALLING_FAST }

    private fun oldBlock(sgv: Double, sgvLevel: Long, arrow: String, delta: Double?, ageMinutes: Long?): OldBlock {
        if (ageMinutes == null) return OldBlock.NONE
        val range = OrbitFaceLogic.range(sgv, sgvLevel, arrow, delta, FaceState.BgAge.FRESH)
        return when {
            FaceState.isLow(range) || (sgv > 0.0 && sgv <= OrbitFaceLogic.SENTINEL_LOW_MGDL) -> OldBlock.LOW
            OrbitFaceLogic.fastFall(arrow, delta)                                                -> OldBlock.FALLING_FAST
            else                                                                                 -> OldBlock.NONE
        }
    }

    private fun oldWhy(p: QuickBolusPicker, input: BolusRequestGuard.Input, block: OldBlock): String {
        val smallest = p.amounts.minOrNull() ?: return "OFF"
        val c = guard.check(input.copy(amount = smallest, allowedAmounts = p.amounts))
        return when {
            c.state == State.HIDDEN && c.reason == Reason.NO_WEAR_CONTROL         -> "NO_WEAR_CONTROL"
            c.state == State.HIDDEN                                               -> "OFF"
            c.reason == Reason.PENDING                                            -> "PENDING"
            c.reason == Reason.STALE_DATA                                         -> "STALE"
            block == OldBlock.LOW                                                 -> "LOW"
            block == OldBlock.FALLING_FAST                                        -> "FALLING_FAST"
            c.reason == Reason.NO_PHONE && guard.phoneReach == PhoneReach.UNKNOWN -> "CHECKING_PHONE"
            c.reason == Reason.NO_PHONE                                           -> "NO_PHONE"
            c.reason == Reason.NO_MAX_BOLUS                                       -> "NO_MAX_BOLUS"
            !guard.isReachConfirmedSince(p.openedAt)                              -> "CHECKING_PHONE"
            else                                                                  -> "NONE"
        }
    }

    /**
     * Sweep: the only condition HW07 changes is the low. Over every guard state (switch, Wear control, first start, a
     * pending request, the phone's answer, data age, max bolus, 2 or 3 amounts) and readings in range, high, falling fast,
     * low, urgent low, the sensor's LO, lows that fall fast, at several ages: wherever the old picker did not say LOW, the
     * new one says exactly the same and enables exactly the same amounts. Where it said LOW, the new one says what the old
     * one said for the same state without the low (a low that falls fast: FALLING_FAST; another lock: that lock; else
     * usable), and it warns about the low.
     */
    @Test fun sweepOnlyTheLowChanged() {
        val bgs = listOf(
            listOf(120.0, 0L, "→", 1.0), listOf(250.0, 1L, "↗", 5.0), listOf(400.0, 1L, "⇈", 15.0),
            listOf(150.0, 0L, "⇊", -12.0), listOf(150.0, 0L, "↘", -20.0), listOf(150.0, 0L, "X", -3.0),
            listOf(72.0, 0L, "→", 0.0), listOf(71.0, -1L, "→", 0.0), listOf(65.0, -1L, "→", -1.0), listOf(65.0, -1L, "↓", -5.0),
            listOf(65.0, -1L, "↓", -10.0), listOf(65.0, -1L, "⇊", -12.0), listOf(65.0, -1L, "X", -3.0), listOf(53.0, -1L, "→", 0.0),
            listOf(53.0, 0L, "→", 0.0), listOf(50.0, -1L, "⇊", -12.0), listOf(39.0, -1L, "", 0.0), listOf(39.0, 0L, "??", null),
            listOf(0.0, 0L, "", null)
        )
        val ages = listOf<Long?>(null, 1L, 11L, 12L, 13L, 40L)
        var cases = 0
        var unlocked = 0
        var stillLocked = 0
        for (amounts in listOf(two, three)) for (prefOn in listOf(true, false)) for (wear in listOf(true, false))
            for (first in listOf(false, true)) for (pending in listOf(false, true)) for (reach in 0..3)
                for (bgAgeMs in listOf(60_000L, BolusRequestGuard.DATA_FRESH_MS, 13 * 60_000L)) for (max in listOf(2.0, Double.NaN, 0.3)) {
                    setUp()
                    if (pending) store.lastSentAt = now - 5_000
                    if (reach == 1) guard.onReachAnswer(false)
                    if (reach == 2) guard.onReachAnswer(true) // before the picker opened
                    now += 10
                    val p = QuickBolusPicker({ now }, guard, amounts)
                    now += 50
                    if (reach == 3) guard.onReachAnswer(true) // after opening
                    now += QuickBolusPicker.INPUT_LOCK_MS
                    val input = input(amounts, max, prefOn, wear, bgTime = now - bgAgeMs, firstStart = first)
                    for (bg in bgs) for (age in ages) {
                        val sgv = bg[0] as Double
                        val level = bg[1] as Long
                        val arrow = bg[2] as String
                        val delta = bg[3] as Double?
                        val old = oldBlock(sgv, level, arrow, delta, age)
                        val snap = QuickBolusPicker.Snapshot(input, QuickBolusPicker.block(sgv, level, arrow, delta, age), QuickBolusPicker.low(sgv, level, arrow, delta, age))
                        val screen = p.screen(snap)
                        val oldWhy = oldWhy(p, input, old)
                        // the warning shows for exactly the readings that were the LOW block
                        assertThat(snap.low != Low.NONE).isEqualTo(old == OldBlock.LOW)
                        val expected = if (oldWhy == "LOW") {
                            oldWhy(p, input, if (OrbitFaceLogic.fastFall(arrow, delta)) OldBlock.FALLING_FAST else OldBlock.NONE)
                        } else oldWhy
                        assertThat(screen.why.name).isEqualTo(expected)
                        // the same amounts as the old picker gave for that state
                        val oldButtons = amounts.map { a ->
                            val c = guard.check(input.copy(amount = a, allowedAmounts = amounts))
                            p.phase == Phase.CHOOSING && expected == "NONE" && c.state == State.IDLE
                        }
                        assertThat(screen.buttons.map { it.enabled }).isEqualTo(oldButtons)
                        if (oldWhy == "LOW") if (screen.why == Why.NONE) unlocked++ else stillLocked++
                        cases++
                    }
                }
        assertThat(cases).isGreaterThan(100_000)
        assertThat(unlocked).isGreaterThan(0)
        assertThat(stillLocked).isGreaterThan(0)
    }

    @Test fun maxBolusTextNeverRoundsUp() {
        assertThat(QuickBolusPicker.maxBolusText(1.45, Locale.GERMANY)).isEqualTo("1,45")
        assertThat(QuickBolusPicker.maxBolusText(1.499, Locale.GERMANY)).isEqualTo("1,49")
        assertThat(QuickBolusPicker.maxBolusText(2.0, Locale.GERMANY)).isEqualTo("2,0")
        assertThat(QuickBolusPicker.maxBolusText(1.5, Locale.GERMANY)).isEqualTo("1,5")
        assertThat(QuickBolusPicker.maxBolusText(10.0, Locale.US)).isEqualTo("10.0")
        assertThat(QuickBolusPicker.maxBolusText(0.3, Locale.GERMANY)).isEqualTo("0,3")
    }

    @Test fun singleRequestThenNothing() {
        val p = ready()
        assertThat(p.onAmountTap(1.0, snap())).isEqualTo(TapResult.Send(1.0))
        assertThat(p.phase).isEqualTo(Phase.WAITING)
        assertThat(p.sentAmount).isEqualTo(1.0)
        assertThat(store.lastSentAt).isEqualTo(now)
        now += 100
        for (a in three) assertThat(p.onAmountTap(a, snap())).isEqualTo(TapResult.Ignored)
        assertThat(p.screen(snap()).buttons.none { it.enabled }).isTrue()
        assertThat(store.lastSentAt).isEqualTo(now - 100)
    }

    @Test fun timeoutShowsNoAnswerAndNeverResends() {
        val p = ready()
        assertThat(p.onAmountTap(0.5, snap())).isEqualTo(TapResult.Send(0.5))
        val sentAt = store.lastSentAt
        now += QuickBolusPicker.ANSWER_TIMEOUT_MS - 1
        assertThat(p.tick()).isEqualTo(Tick.NONE)
        now += 1
        assertThat(p.tick()).isEqualTo(Tick.REDRAW)
        assertThat(p.phase).isEqualTo(Phase.NO_ANSWER)
        // no re-send: taps are ignored, the stored time stays the one of the single request
        assertThat(p.onAmountTap(0.5, snap())).isEqualTo(TapResult.Ignored)
        assertThat(store.lastSentAt).isEqualTo(sentAt)
        now += QuickBolusPicker.NO_ANSWER_SHOW_MS
        assertThat(p.tick()).isEqualTo(Tick.CLOSE)
        assertThat(p.phase).isEqualTo(Phase.CLOSED)
    }

    @Test fun idleCloseAfter10s() {
        val p = ready()
        now = p.openedAt + 9_000
        p.onTouch()
        now += QuickBolusPicker.IDLE_MS - 1
        assertThat(p.tick()).isEqualTo(Tick.NONE)
        now += 1
        assertThat(p.tick()).isEqualTo(Tick.CLOSE)
    }

    @Test fun closeButtonAfterTheLock() {
        val p = ready()
        assertThat(p.onClose()).isTrue()
        assertThat(p.phase).isEqualTo(Phase.CLOSED)
        assertThat(p.onAmountTap(0.5, snap())).isEqualTo(TapResult.Ignored)
    }

    @Test fun pickerRequestLocksTheFaceBall() {
        val p = ready()
        assertThat(p.onAmountTap(0.5, snap())).isEqualTo(TapResult.Send(0.5))
        // the face (same store) is now SENT for 30 s
        val face = BolusRequestGuard(clock = { now }, store = store)
        face.onReachAnswer(true)
        now += 1_000
        assertThat(face.check(input(amounts = BolusRequestPrefs.pickerAmounts(false)).copy(amount = 0.5)).state).isEqualTo(State.SENT)
        now += BolusRequestGuard.PENDING_MS
        assertThat(face.check(input().copy(amount = 0.5)).state).isEqualTo(State.IDLE)
    }

    @Test fun faceBallRequestLocksThePicker() {
        store.lastSentAt = now - 5_000
        val p = ready()
        val s = p.screen(snap())
        assertThat(s.why).isEqualTo(Why.PENDING)
        assertThat(s.buttons.none { it.enabled }).isTrue()
        assertThat(p.onAmountTap(0.5, snap())).isEqualTo(TapResult.Refused(Why.PENDING))
        assertThat(store.lastSentAt).isEqualTo(now - 5_000 - 50 - QuickBolusPicker.INPUT_LOCK_MS)
    }

    @Test fun openingFromTheFaceDoesNotLock() {
        // the face's double tap in picker mode: SEND without storing the send time
        val face = BolusRequestGuard(clock = { now }, store = store)
        face.onReachAnswer(true)
        val i = input(amounts = three)
        assertThat(face.onTap(1L, true, i, commitSend = false).result).isEqualTo(FaceTap.ARM)
        now += 200
        face.onReachAnswer(true)
        now += 200
        assertThat(face.onTap(2L, true, i, commitSend = false).result).isEqualTo(FaceTap.SEND)
        assertThat(store.lastSentAt).isEqualTo(0L)
        assertThat(face.isPending).isFalse()
        // ... and the picker it opened is free to send
        val p = ready()
        assertThat(p.onAmountTap(1.5, snap())).isEqualTo(TapResult.Send(1.5))
    }

    @Test fun offWhenSwitchedOffOrWearControlOff() {
        val p = ready()
        assertThat(p.screen(QuickBolusPicker.Snapshot(input().copy(prefOn = false), Block.NONE)).why).isEqualTo(Why.OFF)
        assertThat(p.screen(QuickBolusPicker.Snapshot(input().copy(wearControl = false), Block.NONE)).why).isEqualTo(Why.NO_WEAR_CONTROL)
        assertThat(p.screen(QuickBolusPicker.Snapshot(input().copy(firstStart = true), Block.NONE)).why).isEqualTo(Why.OFF)
    }

    @Test fun amountNotOfferedIsIgnored() {
        val p = ready(two)
        assertThat(p.onAmountTap(1.5, snap(amounts = two))).isEqualTo(TapResult.Ignored)
        assertThat(p.onAmountTap(2.0, snap(amounts = two))).isEqualTo(TapResult.Ignored)
        assertThat(store.lastSentAt).isEqualTo(0L)
    }

    @Test fun guardSendSingleNeverAboveTheHardCeiling() {
        guard.onReachAnswer(true)
        now += 1
        val above = input(amounts = listOf(0.5, 1.0, 1.5, 2.0), maxBolus = 5.0).copy(amount = 2.0)
        assertThat(guard.sendSingle(above, reachSince = 0L)).isEqualTo(Reason.AMOUNT_INVALID)
        assertThat(store.lastSentAt).isEqualTo(0L)
    }

    @Test fun germanDecimalCommas() {
        assertThat(QuickBolusPicker.amountText(0.5, Locale.GERMANY)).isEqualTo("0,5")
        assertThat(QuickBolusPicker.amountText(1.5, Locale.GERMANY)).isEqualTo("1,5")
        assertThat(QuickBolusPicker.amountText(1.0, Locale.US)).isEqualTo("1.0")
    }
}
