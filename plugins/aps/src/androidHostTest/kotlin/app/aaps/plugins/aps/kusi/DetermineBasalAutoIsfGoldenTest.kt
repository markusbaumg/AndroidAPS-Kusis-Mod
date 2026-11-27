package app.aaps.plugins.aps.kusi

import app.aaps.core.interfaces.aps.AutosensResult
import app.aaps.core.interfaces.aps.CurrentTemp
import app.aaps.core.interfaces.aps.GlucoseStatusSMB
import app.aaps.core.interfaces.aps.IobTotal
import app.aaps.core.interfaces.aps.MealData
import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
import app.aaps.core.interfaces.aps.RT
import app.aaps.plugins.aps.openAPSAutoISF.DetermineBasalAutoISF
import app.aaps.shared.tests.TestBaseWithProfile
import org.junit.jupiter.api.Test
import java.io.File
import java.security.MessageDigest
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.fail

/**
 * KUSI: smb-triangle (round 2). What `DetermineBasalAutoISF.determine_basal` returns, pinned for a set of inputs:
 * a grid of BG, delta and IOB with SMB allowed, and special cases (high temp running, SMB not allowed, a bolus
 * a minute ago, a temp target, carbs, the CGM data checks, the non-finite abort with and without a high temp,
 * AutoISF mode). Per case: SMB units, temp basal rate and duration, eventual BG, insulinReq, carbsReq and a
 * SHA-256 of the whole serialized result (reason, predictions, console lines included).
 *
 * The golden lines below were recorded on the code before the display-only `DOSING:` commit that resets
 * `lastSmbOn` at the start of a run (DOSING_REVIEW_R2.md (3)), and must stay the same after it: that commit
 * changes no dosing output. Every case is run twice: one after the other on one shared instance (so the state a
 * run leaves behind reaches the next one) and each on a new instance; both must give the golden line, which
 * shows that no state of an earlier run reaches the result.
 */
class DetermineBasalAutoIsfGoldenTest : TestBaseWithProfile() {

    private val currentTime = 1656358822000L

    class Case(
        val name: String,
        val bg: Double,
        val delta: Double,
        val iob: Double,
        val currentTemp: CurrentTemp = CurrentTemp(0, 0.0, null),
        val microBolusAllowed: Boolean = true,
        val lastBolusAgoMin: Long = 60,
        val mealCob: Double = 0.0,
        val carbs: Double = 0.0,
        val lastCarbAgoMin: Long = 240,
        val flatBGs: Boolean = false,
        val bgAgeMin: Long = 0,
        val autoIsfMode: Boolean = false,
        val profile: (OapsProfileAutoIsf) -> OapsProfileAutoIsf = { it }
    )

    private fun baseProfile() = OapsProfileAutoIsf(
        dia = 0.0,
        min_5m_carbimpact = 8.0,
        max_iob = 7.0,
        max_daily_basal = 1.0,
        max_basal = 4.0,
        min_bg = 100.0,
        max_bg = 100.0,
        target_bg = 100.0,
        carb_ratio = 10.0,
        sens = 50.0,
        autosens_adjust_targets = false,
        max_daily_safety_multiplier = 3.0,
        current_basal_safety_multiplier = 4.0,
        high_temptarget_raises_sensitivity = false,
        low_temptarget_lowers_sensitivity = false,
        sensitivity_raises_target = false,
        resistance_lowers_target = false,
        adv_target_adjustments = false,
        exercise_mode = false,
        half_basal_exercise_target = 160,
        maxCOB = 120,
        skip_neutral_temps = false,
        remainingCarbsCap = 90,
        enableUAM = true,
        A52_risk_enable = false,
        SMBInterval = 3,
        enableSMB_with_COB = true,
        enableSMB_with_temptarget = false,
        allowSMB_with_high_temptarget = false,
        enableSMB_always = true,
        enableSMB_after_carbs = false,
        maxSMBBasalMinutes = 30,
        maxUAMSMBBasalMinutes = 30,
        bolus_increment = 0.05,
        carbsReqThreshold = 1,
        current_basal = 1.0,
        temptargetSet = false,
        autosens_max = 1.2,
        out_units = "mg/dl",
        lgsThreshold = null,
        variable_sens = 50.0,
        autoISF_version = "3.0",
        enable_autoISF = false,
        autoISF_max = 1.0,
        autoISF_min = 1.0,
        bgAccel_ISF_weight = 0.0,
        bgBrake_ISF_weight = 0.0,
        pp_ISF_weight = 0.0,
        lower_ISFrange_weight = 0.0,
        higher_ISFrange_weight = 0.0,
        dura_ISF_weight = 0.0,
        smb_delivery_ratio = 0.5,
        smb_delivery_ratio_min = 0.5,
        smb_delivery_ratio_max = 0.5,
        smb_delivery_ratio_bg_range = 0.0,
        smb_max_range_extension = 1.0,
        enableSMB_EvenOn_OddOff_always = false,
        iob_threshold_percent = 100,
        profile_percentage = 100
    )

    private val highTemp = CurrentTemp(duration = 30, rate = 3.0, minutesrunning = 5)

    /** Ordered so that runs allowing SMBs come right before the cases that stop early or abort. */
    val cases: List<Case> = buildList {
        for (bg in listOf(70.0, 100.0, 130.0, 160.0, 200.0, 260.0))
            for (delta in listOf(-6.0, -2.0, 0.0, 3.0, 8.0))
                for (iob in listOf(0.0, 1.0, 2.5))
                    add(Case("grid bg $bg delta $delta iob $iob", bg, delta, iob))
        add(Case("high temp running", 160.0, 3.0, 1.0, currentTemp = highTemp))
        add(Case("SMB not allowed", 200.0, 8.0, 0.0, microBolusAllowed = false))
        add(Case("bolus a minute ago", 200.0, 8.0, 1.0, lastBolusAgoMin = 1))
        add(Case("high temp target 140", 160.0, 3.0, 1.0) { it.copy(temptargetSet = true, min_bg = 140.0, max_bg = 140.0, target_bg = 140.0) })
        add(Case("carbs 30 g, COB 25", 160.0, 8.0, 1.0, mealCob = 25.0, carbs = 30.0, lastCarbAgoMin = 20))
        add(Case("SMB before abort", 200.0, 8.0, 0.0))
        add(Case("abort, non-finite COB", 200.0, 8.0, 0.0, mealCob = Double.POSITIVE_INFINITY, carbs = 20.0, lastCarbAgoMin = 60))
        add(Case("SMB before abort with high temp", 200.0, 8.0, 0.0))
        add(Case("abort, non-finite COB, high temp", 200.0, 8.0, 0.0, currentTemp = highTemp, mealCob = Double.POSITIVE_INFINITY, carbs = 20.0, lastCarbAgoMin = 60))
        add(Case("SMB before flat BGs", 200.0, 8.0, 0.0))
        add(Case("flat BGs", 120.0, 0.0, 0.0, flatBGs = true))
        add(Case("flat BGs, high temp", 120.0, 0.0, 0.0, currentTemp = highTemp, flatBGs = true))
        add(Case("BG 38", 38.0, 0.0, 0.0))
        add(Case("BG 15 min old", 160.0, 3.0, 1.0, bgAgeMin = 15))
        add(Case("AutoISF mode, bg 160 delta 3", 160.0, 3.0, 1.0, autoIsfMode = true) { it.copy(enable_autoISF = true, variable_sens = 40.0) })
        add(Case("AutoISF mode, bg 260 delta 8", 260.0, 8.0, 2.5, autoIsfMode = true) { it.copy(enable_autoISF = true, variable_sens = 35.0) })
        add(Case("AutoISF mode, bg 100 delta -2", 100.0, -2.0, 0.0, autoIsfMode = true) { it.copy(enable_autoISF = true, variable_sens = 55.0) })
    }

    fun run(sut: DetermineBasalAutoISF, c: Case): RT {
        val iobs = Array(48) { i ->
            val time = currentTime + i * 5 * 60000L
            val iob = c.iob * (1.0 - i / 48.0)
            IobTotal(
                time = time,
                iob = iob,
                activity = iob * 0.008,
                lastBolusTime = currentTime - c.lastBolusAgoMin * 60000L,
                iobWithZeroTemp = IobTotal(time = time, iob = iob, activity = iob * 0.008)
            )
        }
        return sut.determine_basal(
            glucose_status = GlucoseStatusSMB(
                glucose = c.bg, noise = 0.0, delta = c.delta, shortAvgDelta = c.delta, longAvgDelta = c.delta,
                date = currentTime - c.bgAgeMin * 60000L
            ),
            currenttemp = c.currentTemp,
            iob_data_array = iobs,
            profile = c.profile(baseProfile()),
            autosens_data = AutosensResult(ratio = 1.0),
            meal_data = MealData(
                carbs = c.carbs,
                mealCOB = c.mealCob,
                slopeFromMaxDeviation = 0.0,
                slopeFromMinDeviation = 0.0,
                lastBolusTime = currentTime - c.lastBolusAgoMin * 60000L,
                lastCarbTime = currentTime - c.lastCarbAgoMin * 60000L
            ),
            microBolusAllowed = c.microBolusAllowed,
            currentTime = currentTime,
            flatBGsDetected = c.flatBGs,
            autoIsfMode = c.autoIsfMode,
            loop_wanted_smb = "AAPS",
            profile_percentage = 100,
            smb_ratio = 0.5,
            smb_max_range_extension = 1.0,
            iob_threshold_percent = 100,
            activity_consoleLog = "",
            auto_isf_consoleError = mutableListOf(),
            auto_isf_consoleLog = mutableListOf()
        )
    }

    fun newSut() = DetermineBasalAutoISF(profileUtil, preferences)

    private fun line(c: Case, rT: RT): String {
        val sha = MessageDigest.getInstance("SHA-256").digest(rT.serialize().toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
        return "${c.name} | ${rT.units} | ${rT.rate} | ${rT.duration} | ${rT.eventualBG} | ${rT.insulinReq} | ${rT.carbsReq} | $sha"
    }

    @Test
    fun `determine_basal returns the golden result for every case, on a shared and on a new instance`() {
        val shared = newSut()
        val onShared = cases.map { line(it, run(shared, it)) }
        val onNew = cases.map { line(it, run(newSut(), it)) }
        val measured = File("build/kusi-golden").apply { mkdirs() }
        File(measured, "determine-basal-autoisf.txt").writeText(onShared.joinToString("\n") + "\n")
        assertEquals(onShared, onNew, "a run on a shared instance differs from one on a new instance")
        val golden = GOLDEN.trimIndent().lines().filter { it.isNotBlank() }
        val problems = ArrayList<String>()
        if (golden.size != onShared.size) problems += "golden has ${golden.size} lines, measured ${onShared.size}"
        onShared.zip(golden).forEach { (m, g) -> if (m != g) problems += "expected: $g\n measured: $m" }
        if (problems.isNotEmpty()) fail(problems.joinToString("\n"))
    }

    private fun case(name: String): Case = cases.first { it.name == name }

    /**
     * KUSI: smb-triangle. `lastSmbOn` and `lastSmbOffReason` (read by the plugin into `AutoIsfFactors`, shown as
     * the SMB triangle) describe the run that just ended. A run that ends before the SMB decision (the CGM data
     * checks, the non-finite abort) leaves both null, never the decision of the run before.
     */
    @Test
    fun `a run that ends before the SMB decision leaves no SMB state of the run before`() {
        val pairs = listOf(
            "SMB before abort" to "abort, non-finite COB",
            "SMB before abort with high temp" to "abort, non-finite COB, high temp",
            "SMB before flat BGs" to "flat BGs",
            "SMB before flat BGs" to "flat BGs, high temp",
            "SMB before flat BGs" to "BG 38",
            "SMB before flat BGs" to "BG 15 min old",
            "SMB not allowed" to "abort, non-finite COB",
            "SMB not allowed" to "flat BGs"
        )
        val problems = ArrayList<String>()
        for ((before, early) in pairs) {
            val sut = newSut()
            run(sut, case(before))
            val beforeState = sut.lastSmbOn to sut.lastSmbOffReason
            if (beforeState.first == null) problems += "$before: no SMB decision"
            run(sut, case(early))
            if (sut.lastSmbOn != null || sut.lastSmbOffReason != null)
                problems += "$early after $before: lastSmbOn ${sut.lastSmbOn}, lastSmbOffReason ${sut.lastSmbOffReason} (the run before had $beforeState)"
        }
        if (problems.isNotEmpty()) fail(problems.joinToString("\n"))
    }

    @Test
    fun `a run that reaches the SMB decision sets the SMB state`() {
        val sut = newSut()
        run(sut, case("SMB before abort"))
        assertEquals(true, sut.lastSmbOn)
        assertNull(sut.lastSmbOffReason)
        run(sut, case("SMB not allowed"))
        assertEquals(false, sut.lastSmbOn)
        assertNotNull(sut.lastSmbOffReason)
        run(sut, case("flat BGs"))
        run(sut, case("SMB before abort"))
        assertEquals(true, sut.lastSmbOn)
        assertNull(sut.lastSmbOffReason)
    }

    /** The cases cover what they are meant to: SMBs given, both early returns reached. */
    @Test
    fun `the cases reach an SMB, the CGM data checks and the non-finite abort`() {
        val sut = newSut()
        val results = cases.associate { it.name to run(sut, it) }
        assert((results.getValue("SMB before abort").units ?: 0.0) > 0.0)
        assert(results.getValue("abort, non-finite COB").reason.contains("Aborting run:"))
        assertNull(results.getValue("abort, non-finite COB").units)
        assertEquals(1.0, results.getValue("abort, non-finite COB, high temp").rate)
        assert(results.getValue("flat BGs").reason.contains("CGM data is unchanged"))
        assert(results.getValue("BG 38").reason.contains("CGM is calibrating"))
        assert(results.values.count { (it.units ?: 0.0) > 0.0 } >= 10)
    }

    companion object {

        /** Recorded on the code before the lastSmbOn reset (commit parent of the `DOSING:` smb-triangle commit). */
        private const val GOLDEN = """
            grid bg 70.0 delta -6.0 iob 0.0 | null | 0.0 | 90 | 34.0 | 0.0 | null | dd8520c57b25e16d
            grid bg 70.0 delta -6.0 iob 1.0 | null | 0.0 | 120 | -4.0 | 0.0 | 13 | e726d635f0d8eb49
            grid bg 70.0 delta -6.0 iob 2.5 | null | 0.0 | 120 | -61.0 | 0.0 | 25 | 1b3dfa95778cb49a
            grid bg 70.0 delta -2.0 iob 0.0 | null | 0.0 | 60 | 58.0 | 0.0 | null | 16b1dece176e4fe0
            grid bg 70.0 delta -2.0 iob 1.0 | null | 0.0 | 90 | 20.0 | 0.0 | 9 | 860b51de28d8ddf7
            grid bg 70.0 delta -2.0 iob 2.5 | null | 0.0 | 120 | 39.0 | 0.0 | 24 | 05f85c0ee0695d9a
            grid bg 70.0 delta 0.0 iob 0.0 | null | 0.0 | 30 | 70.0 | 0.0 | null | 1ceeb75b80877246
            grid bg 70.0 delta 0.0 iob 1.0 | null | 0.0 | 60 | 56.0 | 0.0 | 8 | 89fba5d37ec0c4dd
            grid bg 70.0 delta 0.0 iob 2.5 | null | 0.0 | 90 | 39.0 | 0.0 | 23 | 762c6adf5739c9d3
            grid bg 70.0 delta 3.0 iob 0.0 | null | 0.48 | 30 | 123.0 | -0.26 | null | 9c7307f0d115744c
            grid bg 70.0 delta 3.0 iob 1.0 | null | 0.0 | 30 | 109.0 | -0.8 | null | 6f3dd300c6ce359a
            grid bg 70.0 delta 3.0 iob 2.5 | null | 0.040000000000000036 | 30 | 88.0 | 0.0 | null | 67017721a52b2152
            grid bg 70.0 delta 8.0 iob 0.0 | null | 1.56 | 30 | 210.0 | 0.28 | null | 50aa444fcd68f6c6
            grid bg 70.0 delta 8.0 iob 1.0 | null | 0.36 | 30 | 196.0 | -0.32 | null | 522c6d1e4fe19bc4
            grid bg 70.0 delta 8.0 iob 2.5 | null | 0.0 | 30 | 175.0 | -1.06 | null | 1156d2699d8f8cd3
            grid bg 100.0 delta -6.0 iob 0.0 | null | 0.0 | 30 | 64.0 | 0.0 | null | 11260774c36ce20c
            grid bg 100.0 delta -6.0 iob 1.0 | null | 0.0 | 90 | 26.0 | 0.0 | null | bcf06225064746d8
            grid bg 100.0 delta -6.0 iob 2.5 | null | 0.0 | 120 | -31.0 | 0.0 | 15 | 697834fcaebd9cff
            grid bg 100.0 delta -2.0 iob 0.0 | null | 0.040000000000000036 | 30 | 88.0 | 0.0 | null | 91db45d04c548b4b
            grid bg 100.0 delta -2.0 iob 1.0 | null | 0.0 | 60 | 50.0 | 0.0 | null | b30e5dad547905c8
            grid bg 100.0 delta -2.0 iob 2.5 | null | 0.0 | 90 | 39.0 | 0.0 | null | 58ad6d0653defe4c
            grid bg 100.0 delta 0.0 iob 0.0 | null | 1.0 | 30 | 100.0 | 0.0 | null | 52e390e5eeb97da4
            grid bg 100.0 delta 0.0 iob 1.0 | null | 0.0 | 60 | 86.0 | 0.0 | null | 89c0792d7997afb8
            grid bg 100.0 delta 0.0 iob 2.5 | null | 0.0 | 30 | 65.0 | 0.0 | null | d4f85dc701045fc2
            grid bg 100.0 delta 3.0 iob 0.0 | 0.3 | 2.2 | 30 | 153.0 | 0.6 | null | 3f368ffad811588e
            grid bg 100.0 delta 3.0 iob 1.0 | null | 0.0 | 30 | 139.0 | -0.2 | null | 4185e69c490b193e
            grid bg 100.0 delta 3.0 iob 2.5 | null | 0.0 | 60 | 118.0 | -1.04 | null | 906ff682a84bb077
            grid bg 100.0 delta 8.0 iob 0.0 | 0.5 | 3.0 | 30 | 240.0 | 1.58 | null | d773e7a944ab14af
            grid bg 100.0 delta 8.0 iob 1.0 | 0.1 | 0.13 | 30 | 226.0 | 0.28 | null | 713d4fb976e3406d
            grid bg 100.0 delta 8.0 iob 2.5 | null | 0.0 | 60 | 205.0 | -0.46 | null | 6be124afb0251afb
            grid bg 130.0 delta -6.0 iob 0.0 | null | 0.52 | 30 | 94.0 | 0.0 | null | 4d78bd642af74bc6
            grid bg 130.0 delta -6.0 iob 1.0 | null | 0.0 | 60 | 56.0 | 0.0 | null | fb5b5d4e145fa41f
            grid bg 130.0 delta -6.0 iob 2.5 | null | 0.0 | 120 | -1.0 | 0.0 | null | a7e0e34a98e9ce51
            grid bg 130.0 delta -2.0 iob 0.0 | 0.15 | 1.72 | 30 | 118.0 | 0.36 | null | 5864846849916ebf
            grid bg 130.0 delta -2.0 iob 1.0 | null | 0.0 | 30 | 80.0 | 0.0 | null | 77f49019b41f48bc
            grid bg 130.0 delta -2.0 iob 2.5 | null | 0.0 | 60 | 60.0 | 0.0 | null | 9091fcc14226c660
            grid bg 130.0 delta 0.0 iob 0.0 | 0.3 | 2.2 | 30 | 130.0 | 0.6 | null | d323ee8caf374d49
            grid bg 130.0 delta 0.0 iob 1.0 | null | 1.16 | 30 | 116.0 | 0.08 | null | 3256ba03f543e65c
            grid bg 130.0 delta 0.0 iob 2.5 | null | 0.6 | 30 | 95.0 | 0.0 | null | 48da6049e5ebd208
            grid bg 130.0 delta 3.0 iob 0.0 | 0.5 | 3.0 | 30 | 183.0 | 1.2 | null | c852678d7b0a1fd0
            grid bg 130.0 delta 3.0 iob 1.0 | 0.3 | 0.77 | 30 | 169.0 | 0.68 | null | 8da2358c763ab493
            grid bg 130.0 delta 3.0 iob 2.5 | null | 0.0 | 60 | 148.0 | -0.44 | null | 3f3940d6b5de176b
            grid bg 130.0 delta 8.0 iob 0.0 | 0.5 | 3.0 | 30 | 270.0 | 2.18 | null | e067ab330dcc3d93
            grid bg 130.0 delta 8.0 iob 1.0 | 0.5 | 3.0 | 30 | 256.0 | 1.34 | null | ec3a10d6e9944635
            grid bg 130.0 delta 8.0 iob 2.5 | 0.05 | 0.0 | 60 | 235.0 | 0.14 | null | a6e251934e44570e
            grid bg 160.0 delta -6.0 iob 0.0 | 0.2 | 1.96 | 30 | 124.0 | 0.48 | null | dfb82fc4cc4ee24c
            grid bg 160.0 delta -6.0 iob 1.0 | null | 0.0 | 30 | 86.0 | 0.0 | null | 80549b3dbd523014
            grid bg 160.0 delta -6.0 iob 2.5 | null | 0.0 | 90 | 29.0 | 0.0 | null | 8948e7d3d5058367
            grid bg 160.0 delta -2.0 iob 0.0 | 0.45 | 2.92 | 30 | 148.0 | 0.96 | null | 1bca50dce301748d
            grid bg 160.0 delta -2.0 iob 1.0 | 0.1 | 1.4 | 30 | 110.0 | 0.2 | null | 32dff57b20bd835f
            grid bg 160.0 delta -2.0 iob 2.5 | null | 0.45999999999999996 | 30 | 90.0 | 0.0 | null | 54b93b9c51d18be9
            grid bg 160.0 delta 0.0 iob 0.0 | 0.5 | 3.0 | 30 | 160.0 | 1.2 | null | 4a90fa52ba04d932
            grid bg 160.0 delta 0.0 iob 1.0 | 0.3 | 2.3600000000000003 | 30 | 146.0 | 0.68 | null | 82b83899a31ff311
            grid bg 160.0 delta 0.0 iob 2.5 | null | 0.0 | 60 | 125.0 | -0.36 | null | ae9e321182c77448
            grid bg 160.0 delta 3.0 iob 0.0 | 0.5 | 3.0 | 30 | 213.0 | 1.8 | null | 7f6b0c411eed5e97
            grid bg 160.0 delta 3.0 iob 1.0 | 0.5 | 3.0 | 30 | 199.0 | 1.38 | null | eeecca5bf501e98e
            grid bg 160.0 delta 3.0 iob 2.5 | 0.05 | 0.0 | 60 | 178.0 | 0.16 | null | 24722b0fe92b1c6b
            grid bg 160.0 delta 8.0 iob 0.0 | 0.5 | 3.0 | 30 | 300.0 | 2.78 | null | b3c99bfa9a08a44c
            grid bg 160.0 delta 8.0 iob 1.0 | 0.5 | 3.0 | 30 | 286.0 | 2.52 | null | 7f78c5ea3f85a469
            grid bg 160.0 delta 8.0 iob 2.5 | 0.35 | 0.0 | 30 | 265.0 | 0.74 | null | 074ce8548fe01157
            grid bg 200.0 delta -6.0 iob 0.0 | 0.5 | 3.0 | 30 | 164.0 | 1.28 | null | bc42b96ad8b7f7a2
            grid bg 200.0 delta -6.0 iob 1.0 | 0.25 | 2.04 | 30 | 126.0 | 0.52 | null | 738beef11b3cdcb6
            grid bg 200.0 delta -6.0 iob 2.5 | null | 0.0 | 30 | 69.0 | 0.0 | null | decdf0a4ac9d57cc
            grid bg 200.0 delta -2.0 iob 0.0 | 0.5 | 3.0 | 30 | 188.0 | 1.76 | null | 9dc6106def8812bf
            grid bg 200.0 delta -2.0 iob 1.0 | 0.5 | 3.0 | 30 | 150.0 | 1.0 | null | 70701f89f55f822e
            grid bg 200.0 delta -2.0 iob 2.5 | 0.1 | 0.37 | 30 | 130.0 | 0.22 | null | 6110b45f2a9b392e
            grid bg 200.0 delta 0.0 iob 0.0 | 0.5 | 3.0 | 30 | 200.0 | 2.0 | null | 4a2bf91856b8d2f4
            grid bg 200.0 delta 0.0 iob 1.0 | 0.5 | 3.0 | 30 | 186.0 | 1.48 | null | ec8b47f8c2421b2d
            grid bg 200.0 delta 0.0 iob 2.5 | 0.3 | 0.6 | 30 | 165.0 | 0.66 | null | fd5bcefed79032f2
            grid bg 200.0 delta 3.0 iob 0.0 | 0.5 | 3.0 | 30 | 253.0 | 2.6 | null | 0f4f62bbdc25b1c9
            grid bg 200.0 delta 3.0 iob 1.0 | 0.5 | 3.0 | 30 | 239.0 | 2.18 | null | 6ccd34b0ea960154
            grid bg 200.0 delta 3.0 iob 2.5 | 0.5 | 0.93 | 30 | 218.0 | 1.34 | null | f7757cdc522ac5c4
            grid bg 200.0 delta 8.0 iob 0.0 | 0.5 | 3.0 | 30 | 340.0 | 3.58 | null | ce106073cf0b26a9
            grid bg 200.0 delta 8.0 iob 1.0 | 0.5 | 3.0 | 30 | 326.0 | 3.32 | null | 0be0098de1b897b9
            grid bg 200.0 delta 8.0 iob 2.5 | 0.5 | 3.0 | 30 | 305.0 | 2.06 | null | 8623acda49b4804f
            grid bg 260.0 delta -6.0 iob 0.0 | 0.5 | 3.0 | 30 | 224.0 | 2.48 | null | 1bce945e36f944c2
            grid bg 260.0 delta -6.0 iob 1.0 | 0.5 | 3.0 | 30 | 186.0 | 1.72 | null | 58759cc6195a7cc6
            grid bg 260.0 delta -6.0 iob 2.5 | 0.25 | 2.16 | 30 | 129.0 | 0.58 | null | e457cd7820e1fb8d
            grid bg 260.0 delta -2.0 iob 0.0 | 0.5 | 3.0 | 30 | 248.0 | 2.96 | null | 04786227e86cfe93
            grid bg 260.0 delta -2.0 iob 1.0 | 0.5 | 3.0 | 30 | 210.0 | 2.2 | null | 76f4d6a9c112e295
            grid bg 260.0 delta -2.0 iob 2.5 | 0.5 | 3.0 | 30 | 190.0 | 1.44 | null | 2711ef4ad37d122f
            grid bg 260.0 delta 0.0 iob 0.0 | 0.5 | 3.0 | 30 | 260.0 | 3.2 | null | 8a6d52308d405952
            grid bg 260.0 delta 0.0 iob 1.0 | 0.5 | 3.0 | 30 | 246.0 | 2.68 | null | 6fd176ca0fb88c95
            grid bg 260.0 delta 0.0 iob 2.5 | 0.5 | 3.0 | 30 | 225.0 | 1.9 | null | 00bfcf6d6a3317f6
            grid bg 260.0 delta 3.0 iob 0.0 | 0.5 | 3.0 | 30 | 313.0 | 3.8 | null | 84f56926a02fcd23
            grid bg 260.0 delta 3.0 iob 1.0 | 0.5 | 3.0 | 30 | 299.0 | 3.38 | null | b1ca67c2c4a20592
            grid bg 260.0 delta 3.0 iob 2.5 | 0.5 | 3.0 | 30 | 278.0 | 2.6 | null | af6f198b46736886
            grid bg 260.0 delta 8.0 iob 0.0 | 0.5 | 3.0 | 30 | 400.0 | 4.78 | null | 062bbd6424a7fab4
            grid bg 260.0 delta 8.0 iob 1.0 | 0.5 | 3.0 | 30 | 386.0 | 4.52 | null | f0671e4d01889689
            grid bg 260.0 delta 8.0 iob 2.5 | 0.5 | 3.0 | 30 | 365.0 | 3.72 | null | f0ca27a14528acf6
            high temp running | 0.5 | null | null | 199.0 | 1.38 | null | 847c6e262269f036
            SMB not allowed | null | 3.0 | 30 | 340.0 | 3.58 | null | 2fc617dab36c4c6d
            bolus a minute ago | null | 3.0 | 30 | 326.0 | 3.32 | null | e7c02948afc3480f
            high temp target 140 | null | 2.04 | 30 | 199.0 | 0.52 | null | 91e9de7000eecca2
            carbs 30 g, COB 25 | 0.5 | 3.0 | 30 | 286.0 | 2.62 | null | c66af4f1ff875a2a
            SMB before abort | 0.5 | 3.0 | 30 | 340.0 | 3.58 | null | ce106073cf0b26a9
            abort, non-finite COB | null | null | null | 340.0 | 0.0 | null | 7a0e1026f5ebfcdc
            SMB before abort with high temp | 0.5 | 3.0 | 30 | 340.0 | 3.58 | null | ce106073cf0b26a9
            abort, non-finite COB, high temp | null | 1.0 | 30 | 340.0 | 0.0 | null | 4e4e9548f810b5f3
            SMB before flat BGs | 0.5 | 3.0 | 30 | 340.0 | 3.58 | null | ce106073cf0b26a9
            flat BGs | null | null | null | null | null | null | 8ba7361b4671c73e
            flat BGs, high temp | null | 1.0 | 30 | null | null | null | 591faa5e9d1ee6c4
            BG 38 | null | null | null | null | null | null | f5cbab82085dc428
            BG 15 min old | null | null | null | null | null | null | cfed8818c5fdcf10
            AutoISF mode, bg 160 delta 3 | 0.5 | 3.0 | 30 | 201.0 | 1.85 | null | 7e7271a912d5b005
            AutoISF mode, bg 260 delta 8 | 0.5 | 3.0 | 30 | 376.0 | 4.5 | null | 6582f91f69ff1f58
            AutoISF mode, bg 100 delta -2 | null | 0.12 | 30 | 88.0 | 0.0 | null | 0aa295546f72f297
        """
    }
}
