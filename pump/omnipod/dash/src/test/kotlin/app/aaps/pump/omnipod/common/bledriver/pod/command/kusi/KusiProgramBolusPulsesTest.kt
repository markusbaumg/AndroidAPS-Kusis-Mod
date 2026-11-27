package app.aaps.pump.omnipod.common.bledriver.pod.command.kusi

import app.aaps.core.interfaces.utils.Round
import app.aaps.pump.omnipod.common.bledriver.pod.command.ProgramBolusCommand
import app.aaps.pump.omnipod.common.bledriver.pod.definition.ProgramReminder
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/**
 * Kusi check of the Dash bolus command rounding fix (upstream dec98d6397, "a bolus of 16.15 U is no longer refused").
 *
 * The question the owner asked: for every 0.05 U step from 0.05 to 30.00 U, is the pulse count the pod gets the same
 * before and after the fix, for every amount the old code accepted? "Before" is [legacyPulsesOrNull], a frozen copy of
 * the two lines the fix replaced. Run against the old code, [theFrozenCopyIsTheOldBuilderOnTheGrid] shows the copy is
 * exact there.
 *
 * Each step is formed the ways the driver and plain arithmetic form it, because the bug is a float tail: 16.15 is
 * stored as 16.149999999999998..., and 16.15 * 1000 is 16149.999999999998, which `toInt()` cut to 16149.
 */
class KusiProgramBolusPulsesTest {

    /** A step of 0.05 U, k pulses, formed one way. */
    private class Form(val name: String, val units: (k: Int) -> Double)

    private val forms = listOf(
        // What every bolus and SMB is before it reaches the driver: PumpWithConcentrationImpl.deliverTreatment and
        // SafetyPlugin.applyBolusConstraints floor the amount to the pump step with Round.floorTo.
        Form("Round.floorTo(k * 0.05, 0.05)") { k -> Round.floorTo(k * 0.05, 0.05) },
        // What the pod activation sends as prime and cannula insertion volumes (OmnipodDashManagerImpl).
        Form("Round.roundTo(k * 0.05, 0.05)") { k -> Round.roundTo(k * 0.05, 0.05) },
        Form("k * 0.05") { k -> k * 0.05 },
        Form("k / 20.0") { k -> k / 20.0 },
        Form("decimal text") { k -> "${k * 5 / 100}.${(k * 5 % 100).toString().padStart(2, '0')}".toDouble() },
        // Not a driver path: a sum drifts by many float tails (0.05 added 188 times is 9.399999999999999, which the
        // old code refused).
        Form("0.05 added k times") { k -> (1..k).fold(0.0) { sum, _ -> sum + 0.05 } }
    )

    @Test fun everyStepTheOldCodeTookGetsTheSamePulsesAndTheSameCommand() {
        var compared = 0
        for (form in forms) for (k in 1..MAX_PULSES) {
            val units = form.units(k)
            val old = legacyPulsesOrNull(units) ?: continue
            val command = bolus(units)
            assertWithMessage("${form.name}, k=$k, units=$units").that(pulsesOf(command)).isEqualTo(old)
            assertWithMessage("${form.name}, k=$k, units=$units").that(old).isEqualTo(k)
            // buildCommand, which the fix did not change, reads the amount only for the pulse count, so equal pulses
            // are an equal command. Shown here as bytes, checksum included: every form of a step is the same command.
            assertWithMessage("${form.name}, k=$k, units=$units").that(command.encoded)
                .isEqualTo(bolus(Round.roundTo(k * 0.05, 0.05)).encoded)
            compared++
        }
        // 6 forms of 600 steps. The old code refused 16.15 U in 4 forms (not as k * 0.05, which is 16.150000000000002)
        // and 146 of the drifted sums (k = 8..11 and 47..188); everything else it took is compared above.
        assertThat(compared).isEqualTo(6 * MAX_PULSES - 4 - 146)
    }

    @Test fun everyStepIsTakenWithItsOwnPulseCount() {
        for (form in forms) for (k in 1..MAX_PULSES) {
            val units = form.units(k)
            assertWithMessage("${form.name}, k=$k, units=$units").that(pulsesOf(bolus(units))).isEqualTo(k)
        }
    }

    @Test fun theOldCodeRefusedOnlySixteenPointFifteenOfTheStepsTheDriverForms() {
        val driverForms = forms.take(5)
        val refused = driverForms.flatMap { form -> (1..MAX_PULSES).filter { legacyPulsesOrNull(form.units(it)) == null }.map { form.name to it } }
        assertThat(refused).containsExactly("Round.floorTo(k * 0.05, 0.05)" to 323, "Round.roundTo(k * 0.05, 0.05)" to 323, "k / 20.0" to 323, "decimal text" to 323)
    }

    /** The old cut kept some steps one hundredth low; less than half a pulse, so the pod got the same pulses. */
    @Test fun aStepTheOldCodeKeptOneHundredthLowStillHadItsPulses() {
        val units = Round.roundTo(23 * 0.05, 0.05) // 1.15; 1.15 * 100 is 114.99999999999999
        assertThat(legacyStoredUnits(units)).isEqualTo(1.14)
        assertThat(legacyPulsesOrNull(units)).isEqualTo(23)
        assertThat(pulsesOf(bolus(units))).isEqualTo(23)
    }

    @Test fun sixteenPointFifteenIsSentAs323Pulses() {
        assertThat(pulsesOf(bolus(16.15))).isEqualTo(323)
        assertThat(pulsesOf(bolus(Round.floorTo(16.15, 0.05)))).isEqualTo(323)
        assertThat(bolus(16.15).toString()).contains("numberOfTenthPulses=3230,")
    }

    /** Whatever the concentration wrapper floors to the pump step, the builder takes, with floor(amount / 0.05) pulses. */
    @Test fun everyAmountFlooredToThePumpStepIsTaken() {
        for (thousandths in 50..30_000) {
            val asked = thousandths / 1000.0
            val floored = Round.floorTo(asked, 0.05)
            val expected = thousandths / 50
            assertWithMessage("asked=$asked floored=$floored").that(pulsesOf(bolus(floored))).isEqualTo(expected)
            // The old code refused exactly the asked amounts that floor to 16.15 U.
            val old = legacyPulsesOrNull(floored)
            if (thousandths in 16_150 until 16_200) assertWithMessage("asked=$asked").that(old).isNull()
            else assertWithMessage("asked=$asked").that(old).isEqualTo(expected)
        }
    }

    /**
     * Off the 0.05 U grid the accepted band moves by half a thousandth of a unit. No driver path sends such an amount
     * (see [everyAmountFlooredToThePumpStepIsTaken]); pinned here so the change is visible, not hidden.
     */
    @Test fun offTheGridTheAcceptedBandMovesByHalfAThousandth() {
        // Old: accepted [step, step + 0.001), sent as the step. New: accepted [step - 0.0005, step + 0.0005).
        assertThat(legacyPulsesOrNull(0.9996)).isNull()
        assertThat(pulsesOf(bolus(0.9996))).isEqualTo(20)
        assertThat(legacyPulsesOrNull(1.0004)).isEqualTo(20)
        assertThat(pulsesOf(bolus(1.0004))).isEqualTo(20)
        assertThat(legacyPulsesOrNull(1.0007)).isEqualTo(20)
        assertThrows<IllegalArgumentException> { bolus(1.0007) }
        // 1.001 * 1000 is 1000.9999999999999: the old cut took it as 1.00 U as well.
        assertThat(legacyPulsesOrNull(1.001)).isEqualTo(20)
        assertThrows<IllegalArgumentException> { bolus(1.001) }
        assertThat(legacyPulsesOrNull(1.0011)).isNull()
        assertThrows<IllegalArgumentException> { bolus(1.0011) }
        assertThrows<IllegalArgumentException> { bolus(0.07) }
        assertThrows<IllegalArgumentException> { bolus(0.0) }
    }

    /** Valid on both sides of the fix: before it, the copy and the builder are the same code. */
    @Test fun theFrozenCopyIsTheOldBuilderOnTheGrid() {
        for (form in forms) for (k in 1..MAX_PULSES) {
            val units = form.units(k)
            val old = legacyPulsesOrNull(units) ?: continue
            assertWithMessage("${form.name}, k=$k").that(pulsesOf(bolus(units))).isEqualTo(old)
        }
    }

    // The lines of ProgramBolusCommand.Builder.setNumberOfUnits before dec98d6397, and the pulse count of buildCommand.
    private fun legacyPulsesOrNull(numberOfUnits: Double): Int? {
        if (!(numberOfUnits > 0.0)) return null
        if ((numberOfUnits * 1000).toInt() % 50 != 0) return null
        return Math.round(legacyStoredUnits(numberOfUnits) * 20).toShort().toInt()
    }

    private fun legacyStoredUnits(numberOfUnits: Double): Double = (numberOfUnits * 100).toInt() / 100.0

    private fun pulsesOf(command: ProgramBolusCommand): Int {
        val text = command.toString()
        val tenths = Regex("numberOfTenthPulses=(\\d+),").find(text)!!.groupValues[1].toInt()
        // The interlock (program insulin) command carries the pulses too, in bytes 12 and 13.
        val interlock = Regex("byte12And13=(\\d+),").find(text)!!.groupValues[1].toInt()
        assertWithMessage(text).that(tenths).isEqualTo(interlock * 10)
        return interlock
    }

    private fun bolus(units: Double): ProgramBolusCommand = ProgramBolusCommand.Builder()
        .setNumberOfUnits(units)
        .setProgramReminder(ProgramReminder(false, true, 0.toByte()))
        .setDelayBetweenPulsesInEighthSeconds(16.toByte())
        .setUniqueId(37879809)
        .setSequenceNumber(14.toShort())
        .setNonce(1229869870)
        .build()

    companion object {

        private const val MAX_PULSES = 600 // 30.00 U, the pod's largest bolus
    }
}
