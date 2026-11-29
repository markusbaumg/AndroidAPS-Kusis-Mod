package app.aaps.kusi.calmhome.model

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** The one context row: first match of the priority ladder wins (design §4.5). */
class ContextSlotTest {

    private val bolus = ContextRow.BolusRunning(0.45, 1.0, 45)
    private val paused = ContextRow.Paused(123L)
    private val tb = TempBasalNow(1.4, 456L)

    private fun input(
        bolus: ContextRow.BolusRunning? = null,
        podFault: Boolean = false,
        loopNotRunning: Boolean = false,
        pumpUnreachable: Boolean = false,
        range: GlucoseRange? = GlucoseRange.IN_RANGE,
        glucoseOld: Boolean = false,
        age: Long? = 1,
        carbsReq: Int = 0,
        eat: Boolean = false,
        mode: ContextRow.ModeRow? = null,
        podSuspended: Boolean = false,
        banner: BannerKind? = null
    ) = ContextSlot.Input(bolus, podFault, loopNotRunning, tb, pumpUnreachable, range, glucoseOld, age, carbsReq, eat, mode, podSuspended = podSuspended, banner = banner)

    @Test
    fun `calm shows no row`() {
        assertThat(ContextSlot.pick(input())).isNull()
    }

    @Test
    fun `a running manual bolus wins over everything`() {
        val all = input(bolus, podFault = true, loopNotRunning = true, pumpUnreachable = true, range = GlucoseRange.URGENT_LOW, carbsReq = 20, eat = true, mode = paused)
        assertThat(ContextSlot.pick(all)).isEqualTo(bolus)
    }

    @Test
    fun `urgent fixes come next, pod fault first`() {
        assertThat(ContextSlot.pick(input(podFault = true, loopNotRunning = true, pumpUnreachable = true, range = GlucoseRange.URGENT_LOW))).isEqualTo(ContextRow.PodFault)
        assertThat(ContextSlot.pick(input(loopNotRunning = true, pumpUnreachable = true, range = GlucoseRange.LOW))).isEqualTo(ContextRow.LoopNotRunning(tb))
        assertThat(ContextSlot.pick(input(pumpUnreachable = true, range = GlucoseRange.LOW))).isEqualTo(ContextRow.PumpNotReached(null, PumpRuns(tb)))
    }

    @Test
    fun `re-panel 1603 - pump not reached - the row says since when and what the pod runs`() {
        assertThat(ContextSlot.pick(input(pumpUnreachable = true).copy(pumpUnreachableSince = 7L))).isEqualTo(ContextRow.PumpNotReached(7L, PumpRuns(tb)))
        // the normal basal is said too ("Pod: normal basal"), never left out
        assertThat(ContextSlot.pick(input(pumpUnreachable = true).copy(tempBasal = null))).isEqualTo(ContextRow.PumpNotReached(null, PumpRuns(null)))
    }

    // ---------------------------------------------------------------- said once (QA of pair 1605)

    @Test
    fun `said once - under the Pod not reached banner there is no pod row, the slot goes to the next rung`() {
        val banner = BannerKind.PUMP_UNREACHABLE
        // S14: the LOW asking for carbs keeps its row with Carbs eaten
        assertThat(ContextSlot.pick(input(pumpUnreachable = true, range = GlucoseRange.LOW, carbsReq = 15, banner = banner)))
            .isEqualTo(ContextRow.Low(urgent = false, carbsReq = 15))
        assertThat(ContextSlot.pick(input(pumpUnreachable = true, range = GlucoseRange.URGENT_LOW, banner = banner)))
            .isEqualTo(ContextRow.Low(urgent = true, carbsReq = 0))
        assertThat(ContextSlot.pick(input(pumpUnreachable = true, carbsReq = 15, banner = banner))).isEqualTo(ContextRow.CarbsRequired(15))
        assertThat(ContextSlot.pick(input(pumpUnreachable = true, glucoseOld = true, age = 20, banner = banner))).isEqualTo(ContextRow.NoGlucose(20))
        assertThat(ContextSlot.pick(input(pumpUnreachable = true, banner = banner).copy(bgQuality = BgQuality.FLAT))).isEqualTo(ContextRow.BgQualityRow(BgQuality.FLAT))
        assertThat(ContextSlot.pick(input(pumpUnreachable = true, eat = true, mode = paused, banner = banner))).isEqualTo(ContextRow.EatReminder)
        assertThat(ContextSlot.pick(input(pumpUnreachable = true, mode = paused, banner = banner))).isEqualTo(paused)
        assertThat(ContextSlot.pick(input(pumpUnreachable = true, banner = banner).copy(inRange24h = 87))).isEqualTo(ContextRow.InRange24h(87))
        // S12: nothing else to say, no row at all (Open pod = the red Pod segment)
        assertThat(ContextSlot.pick(input(pumpUnreachable = true, banner = banner).copy(pumpUnreachableSince = 7L))).isNull()
        // the rungs above it are unchanged
        assertThat(ContextSlot.pick(input(bolus, pumpUnreachable = true, banner = banner))).isEqualTo(bolus)
        assertThat(ContextSlot.pick(input(podFault = true, pumpUnreachable = true, banner = banner))).isEqualTo(ContextRow.PodFault)
    }

    @Test
    fun `said once - while a newer URGENT notification holds the banner the row says pod not reached and what the pod runs`() {
        (BannerKind.entries.filter { it != BannerKind.PUMP_UNREACHABLE } + null).forEach { banner ->
            assertThat(ContextSlot.pick(input(pumpUnreachable = true, range = GlucoseRange.LOW, carbsReq = 15, banner = banner).copy(pumpUnreachableSince = 7L)))
                .isEqualTo(ContextRow.PumpNotReached(7L, PumpRuns(tb)))
        }
    }

    @Test
    fun `said once - under the Loop not running banner there is no loop row, the slot goes to the next rung`() {
        val banner = BannerKind.LOOP_NOT_RUNNING
        assertThat(ContextSlot.pick(input(loopNotRunning = true, range = GlucoseRange.LOW, carbsReq = 15, banner = banner)))
            .isEqualTo(ContextRow.Low(urgent = false, carbsReq = 15))
        assertThat(ContextSlot.pick(input(loopNotRunning = true, pumpUnreachable = true, banner = banner).copy(pumpUnreachableSince = 7L)))
            .isEqualTo(ContextRow.PumpNotReached(7L, PumpRuns(tb)))
        assertThat(ContextSlot.pick(input(loopNotRunning = true, banner = banner))).isNull()
        // any other banner keeps the loop row
        assertThat(ContextSlot.pick(input(loopNotRunning = true, range = GlucoseRange.LOW, banner = BannerKind.NO_READINGS))).isEqualTo(ContextRow.LoopNotRunning(tb))
    }

    @Test
    fun `said once - under the Pod not reached banner a stalled loop keeps its row and Check loop, not what the pod runs`() {
        assertThat(ContextSlot.pick(input(loopNotRunning = true, pumpUnreachable = true, banner = BannerKind.PUMP_UNREACHABLE).copy(loopAgeMin = 16)))
            .isEqualTo(ContextRow.LoopNotRunning(tb, 16, pumpInBanner = true))
        assertThat(ContextSlot.pick(input(loopNotRunning = true, pumpUnreachable = true, banner = BannerKind.BOLUS_FAILED).copy(loopAgeMin = 16)))
            .isEqualTo(ContextRow.LoopNotRunning(tb, 16, pumpInBanner = false))
    }

    @Test
    fun `said once - under the missed-readings banner No glucose keeps its age and verb, not the banner's sentence`() {
        assertThat(ContextSlot.pick(input(glucoseOld = true, age = 20, banner = BannerKind.NO_READINGS))).isEqualTo(ContextRow.NoGlucose(20, loopInBanner = true))
        // it still holds its rung: nothing below it gets the slot
        assertThat(ContextSlot.pick(input(glucoseOld = true, age = 20, eat = true, mode = paused, banner = BannerKind.NO_READINGS)))
            .isEqualTo(ContextRow.NoGlucose(20, loopInBanner = true))
        assertThat(ContextSlot.pick(input(glucoseOld = true, age = 20, banner = BannerKind.PUMP_UNREACHABLE))).isEqualTo(ContextRow.NoGlucose(20, loopInBanner = false))
        // a stale low keeps the low row above it
        assertThat(ContextSlot.pick(input(range = GlucoseRange.LOW, glucoseOld = true, age = 20, banner = BannerKind.NO_READINGS)))
            .isEqualTo(ContextRow.Low(urgent = false, carbsReq = 0, stale = true))
    }

    @Test
    fun `said once - the pod fault row stays under the pod fault banner, it is the next step (C23)`() {
        assertThat(ContextSlot.pick(input(podFault = true, banner = BannerKind.POD_FAULT))).isEqualTo(ContextRow.PodFault)
    }

    @Test
    fun `re-panel 1603 - the flat row carries what the loop does, the doubled row does not`() {
        assertThat(ContextSlot.pick(input().copy(bgQuality = BgQuality.FLAT, flatLoop = FlatLoop.HOLDS))).isEqualTo(ContextRow.BgQualityRow(BgQuality.FLAT, FlatLoop.HOLDS))
        assertThat(ContextSlot.pick(input().copy(bgQuality = BgQuality.FLAT, flatLoop = FlatLoop.ACTS))).isEqualTo(ContextRow.BgQualityRow(BgQuality.FLAT, FlatLoop.ACTS))
        assertThat(ContextSlot.pick(input().copy(bgQuality = BgQuality.DOUBLED, flatLoop = FlatLoop.HOLDS))).isEqualTo(ContextRow.BgQualityRow(BgQuality.DOUBLED, null))
    }

    @Test
    fun `a suspended pod comes right after a pod fault, before the loop`() {
        assertThat(ContextSlot.pick(input(podSuspended = true, loopNotRunning = true, pumpUnreachable = true, range = GlucoseRange.URGENT_LOW))).isEqualTo(ContextRow.PodSuspended)
        assertThat(ContextSlot.pick(input(podFault = true, podSuspended = true))).isEqualTo(ContextRow.PodFault)
        assertThat(ContextSlot.pick(input(bolus, podSuspended = true))).isEqualTo(bolus)
        assertThat(ContextRow.PodSuspended.tone).isEqualTo(Tone.RED)
    }

    @Test
    fun `low and urgent low carry the carbs AAPS posted, never an invented figure`() {
        assertThat(ContextSlot.pick(input(range = GlucoseRange.URGENT_LOW, carbsReq = 20))).isEqualTo(ContextRow.Low(urgent = true, carbsReq = 20))
        assertThat(ContextSlot.pick(input(range = GlucoseRange.LOW))).isEqualTo(ContextRow.Low(urgent = false, carbsReq = 0))
        assertThat(ContextSlot.pick(input(range = GlucoseRange.LOW, carbsReq = -3))).isEqualTo(ContextRow.Low(urgent = false, carbsReq = 0))
    }

    @Test
    fun `a stale low keeps the low row above no glucose`() {
        assertThat(ContextSlot.pick(input(range = GlucoseRange.LOW, glucoseOld = true, age = 20))).isEqualTo(ContextRow.Low(urgent = false, carbsReq = 0, stale = true))
    }

    @Test
    fun `carbs required while not low, only on fresh glucose`() {
        assertThat(ContextSlot.pick(input(carbsReq = 15))).isEqualTo(ContextRow.CarbsRequired(15))
        assertThat(ContextSlot.pick(input(carbsReq = 15, glucoseOld = true, age = 20))).isEqualTo(ContextRow.NoGlucose(20))
    }

    @Test
    fun `old glucose beats the eat reminder and the mode row`() {
        assertThat(ContextSlot.pick(input(glucoseOld = true, age = 20, eat = true, mode = paused))).isEqualTo(ContextRow.NoGlucose(20))
        assertThat(ContextSlot.pick(input(range = null, glucoseOld = true, age = null))).isEqualTo(ContextRow.NoGlucose(null))
    }

    @Test
    fun `eat reminder beats the mode row, which comes last`() {
        assertThat(ContextSlot.pick(input(eat = true, mode = paused))).isEqualTo(ContextRow.EatReminder)
        assertThat(ContextSlot.pick(input(mode = paused))).isEqualTo(paused)
    }

    // ---------------------------------------------------------------- ship round

    @Test
    fun `Loop adoption 3 - the bolus result comes right after a running bolus, before a pod fault`() {
        val done = ContextRow.BolusDone(delivered = 1.0, planned = 1.0, stopped = false)
        assertThat(ContextSlot.pick(input(podFault = true).copy(bolusDone = done))).isEqualTo(done)
        assertThat(ContextSlot.pick(input(bolus).copy(bolusDone = done))).isEqualTo(bolus)
    }

    @Test
    fun `C05 - the BG quality row comes after No glucose and before the eat reminder`() {
        val flat = ContextRow.BgQualityRow(BgQuality.FLAT)
        assertThat(ContextSlot.pick(input().copy(bgQuality = BgQuality.FLAT))).isEqualTo(flat)
        assertThat(ContextSlot.pick(input(eat = true, mode = paused).copy(bgQuality = BgQuality.FLAT))).isEqualTo(flat)
        assertThat(ContextSlot.pick(input(glucoseOld = true, age = 20).copy(bgQuality = BgQuality.FLAT))).isEqualTo(ContextRow.NoGlucose(20))
        assertThat(ContextSlot.pick(input(range = GlucoseRange.LOW).copy(bgQuality = BgQuality.DOUBLED))).isInstanceOf(ContextRow.Low::class.java)
        assertThat(ContextSlot.pick(input(carbsReq = 15).copy(bgQuality = BgQuality.DOUBLED))).isInstanceOf(ContextRow.CarbsRequired::class.java)
    }

    @Test
    fun `C37 - In range 24 h is the last rung, quiet`() {
        val tir = ContextRow.InRange24h(87)
        assertThat(ContextSlot.pick(input().copy(inRange24h = 87))).isEqualTo(tir)
        assertThat(ContextSlot.pick(input(mode = paused).copy(inRange24h = 87))).isEqualTo(paused)
        assertThat(ContextSlot.pick(input(eat = true).copy(inRange24h = 87))).isEqualTo(ContextRow.EatReminder)
        assertThat(tir.tone).isEqualTo(Tone.NEUTRAL)
    }

    @Test
    fun `the OK on Carbs needed - the carbs row gives the slot to the next rung, a LOW row never`() {
        assertThat(ContextSlot.pick(input(carbsReq = 7).copy(carbsAcked = true))).isNull()
        assertThat(ContextSlot.pick(input(carbsReq = 7, eat = true).copy(carbsAcked = true))).isEqualTo(ContextRow.EatReminder)
        assertThat(ContextSlot.pick(input(carbsReq = 7, mode = paused).copy(carbsAcked = true))).isEqualTo(paused)
        assertThat(ContextSlot.pick(input(carbsReq = 7).copy(carbsAcked = true, inRange24h = 87))).isEqualTo(ContextRow.InRange24h(87))
        assertThat(ContextSlot.pick(input(carbsReq = 15, range = GlucoseRange.LOW).copy(carbsAcked = true))).isEqualTo(ContextRow.Low(urgent = false, carbsReq = 15))
        assertThat(ContextSlot.pick(input(carbsReq = 15, range = GlucoseRange.URGENT_LOW).copy(carbsAcked = true))).isEqualTo(ContextRow.Low(urgent = true, carbsReq = 15))
        // higher rungs are untouched
        assertThat(ContextSlot.pick(input(bolus, carbsReq = 7).copy(carbsAcked = true))).isEqualTo(bolus)
    }
}
