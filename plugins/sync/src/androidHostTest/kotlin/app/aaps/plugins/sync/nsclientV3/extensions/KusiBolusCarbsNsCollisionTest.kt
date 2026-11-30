package app.aaps.plugins.sync.nsclientV3.extensions

import app.aaps.core.data.model.BS
import app.aaps.core.data.model.CA
import app.aaps.core.data.model.ICfg
import app.aaps.core.nssdk.localmodel.treatment.EventType
import app.aaps.core.nssdk.localmodel.treatment.NSBolus
import app.aaps.core.nssdk.localmodel.treatment.NSCarbs
import app.aaps.core.nssdk.mapper.convertToRemoteAndBack
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * KUSI: ns-bolus.
 *
 * Nightscout API v3 identifies a treatment that is posted without an identifier by
 * `uuidv5(device + "_" + date + "_" + eventType)` (lib/api3/shared/operationTools.js, calculateIdentifier).
 * AAPS posts neither an identifier nor a device, so two documents with the same `date` and the same
 * `eventType` are ONE document for Nightscout: the second POST replaces the first (answer 200,
 * isDeduplication). A bolus and its carbs are two documents. When both carry the same millisecond
 * (virtual pump, record-only treatment: both are stamped from one DetailedBolusInfo) and the carbs
 * were uploaded as "Meal Bolus" (the upstream rule for 12 g and more), the carbs document replaced
 * the insulin document and the insulin was gone from Nightscout.
 *
 * The rule pinned here: a carbs document never has an eventType that a bolus document can have.
 */
internal class KusiBolusCarbsNsCollisionTest {

    private val iCfg = ICfg(insulinLabel = "test", insulinEndTime = 6 * 3600 * 1000L, insulinPeakTime = 75 * 60 * 1000L, concentration = 1.0)

    private fun bolus(type: BS.Type, timestamp: Long = T) = BS(timestamp = timestamp, amount = 1.1, type = type, iCfg = iCfg)
    private fun carbs(amount: Double, timestamp: Long = T) = CA(timestamp = timestamp, amount = amount, duration = 0)

    /**
     * What Nightscout builds its identifier from, apart from the device (which AAPS never sends for either).
     * A model of the server rule, not the server: this test reproduces the collision at mapper level only.
     */
    private fun dedupKey(date: Long?, eventType: EventType) = "${date}_${eventType.text}"

    /** The observed case: wizard dose 1.1 U + 20 g, both records at 22:50:25.515. */
    @Test
    fun `wizard bolus and its carbs at the same millisecond are two documents for Nightscout`() {
        val nsBolus = bolus(BS.Type.NORMAL).toNSBolus()
        val nsCarbs = carbs(20.0).toNSCarbs()

        assertThat(nsBolus.date).isEqualTo(nsCarbs.date) // the precondition of the collision
        assertThat(nsBolus.device).isEqualTo(nsCarbs.device)
        assertThat(dedupKey(nsCarbs.date, nsCarbs.eventType)).isNotEqualTo(dedupKey(nsBolus.date, nsBolus.eventType))
    }

    @Test
    fun `no carbs amount gives an eventType that any bolus type uses`() {
        val bolusEventTypes = BS.Type.entries.map { bolus(it).toNSBolus().eventType }.toSet()
        for (amount in listOf(-20.0, 1.0, 5.0, 11.9, 12.0, 20.0, 60.0, 150.0)) {
            val nsCarbs = carbs(amount).toNSCarbs()
            assertThat(bolusEventTypes).doesNotContain(nsCarbs.eventType)
            assertThat(nsCarbs.eventType).isEqualTo(EventType.CARBS_CORRECTION)
        }
    }

    /** The bolus side is not changed by the fix: followers and reports keep reading the same documents. */
    @Test
    fun `bolus eventTypes stay as upstream`() {
        assertThat(bolus(BS.Type.NORMAL).toNSBolus().eventType).isEqualTo(EventType.MEAL_BOLUS)
        assertThat(bolus(BS.Type.SMB).toNSBolus().eventType).isEqualTo(EventType.CORRECTION_BOLUS)
        assertThat(bolus(BS.Type.NORMAL).toNSBolus().insulin).isEqualTo(1.1)
    }

    /** Amount, time and duration of the carbs are untouched: only the label of the document differs. */
    @Test
    fun `carbs content is uploaded unchanged`() {
        val nsCarbs = CA(timestamp = T, amount = 20.0, duration = 3_600_000L, notes = "n").toNSCarbs()
        assertThat(nsCarbs.carbs).isEqualTo(20.0)
        assertThat(nsCarbs.date).isEqualTo(T)
        assertThat(nsCarbs.duration).isEqualTo(3_600_000L)
        assertThat(nsCarbs.notes).isEqualTo("n")
    }

    /**
     * Reading back does not depend on the eventType: a document is carbs because it has carbs, a bolus
     * because it has insulin. Carbs uploaded as "Meal Bolus" by 3.4 or by another AAPS still import.
     */
    @Test
    fun `carbs documents import under either eventType`() {
        for (eventType in listOf(EventType.MEAL_BOLUS, EventType.CARBS_CORRECTION)) {
            val back = carbs(20.0).toNSCarbs().copy(eventType = eventType, identifier = "id").convertToRemoteAndBack()
            assertThat(back).isInstanceOf(NSCarbs::class.java)
            assertThat((back as NSCarbs).toCarbs().amount).isEqualTo(20.0)
            assertThat(back.toCarbs().timestamp).isEqualTo(T)
        }
        val bolusBack = bolus(BS.Type.NORMAL).toNSBolus().convertToRemoteAndBack()
        assertThat(bolusBack).isInstanceOf(NSBolus::class.java)
        assertThat((bolusBack as NSBolus).toBolus(iCfg).amount).isEqualTo(1.1)
    }

    private companion object {

        const val T = 1795816225515L
    }
}
