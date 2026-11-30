package app.aaps.kusi.whatif.input

import app.aaps.kusi.whatif.input.db.DecodedRow
import java.util.TimeZone

/**
 * Builds the common [LoopInput] from one decoded apsResults row: the stored columns as they are, the
 * derived inputs from the phone's printed result ([EchoParser]), provenance and skip flags.
 */
object LoopInputFactory {

    fun from(row: DecodedRow, sourceId: String, build: BuildEra, zone: TimeZone = TimeZone.getDefault()): LoopInput {
        val raw = row.raw
        val rt = row.result
        val consoleError = rt.consoleError ?: emptyList()
        val mba = EchoParser.microBolusAllowed(consoleError)
        val profile = row.profile
        val patched = if (row.legacy) Provenance.PATCHED_LEGACY else Provenance.EXACT_DB
        val provenance = linkedMapOf(
            InputField.GLUCOSE_STATUS to Provenance.EXACT_DB,
            InputField.CURRENT_TEMP to Provenance.EXACT_DB,
            InputField.IOB to Provenance.EXACT_DB,
            InputField.PROFILE to if (row.profilePatched) Provenance.PATCHED_LEGACY else Provenance.EXACT_DB,
            InputField.AUTOSENS to Provenance.EXACT_DB,
            InputField.MEAL to Provenance.EXACT_DB,
            InputField.CURRENT_TIME to Provenance.FROM_ECHO,
            InputField.MICRO_BOLUS_ALLOWED to Provenance.FROM_ECHO,
            InputField.FLAT_BGS to Provenance.FROM_ECHO,
            InputField.ACTIVITY to Provenance.FROM_ECHO,
            InputField.TEMP_TARGET to Provenance.FROM_ECHO,
            InputField.PHONE_RESULT to patched
        )
        val flags = mutableSetOf<InputFlag>()
        if (zone.getOffset(raw.timestamp).toLong() != raw.utcOffset) flags += InputFlag.TZ_MISMATCH
        val gs = row.glucoseStatus
        if (!gs.glucose.isFinite() || !profile.sens.isFinite() || !profile.variable_sens.isFinite() || !row.autosens.ratio.isFinite() ||
            !profile.carb_ratio.isFinite() || row.iob.isEmpty()) flags += InputFlag.NON_FINITE_INPUT
        val deviations = row.deviations.toMutableList()
        if (row.legacy && build.versionName != null && !build.versionName.startsWith("3.")) deviations += "3.4 row in a ${build.versionName} era"
        return LoopInput(
            key = LoopKey(sourceId, raw.timestamp),
            timestamp = raw.timestamp,
            utcOffsetMs = raw.utcOffset,
            build = build,
            currentTime = EchoParser.currentTime(rt, raw.timestamp),
            glucoseStatus = gs,
            currentTemp = row.currentTemp,
            iob = row.iob,
            profile = profile,
            autosens = row.autosens,
            meal = row.meal,
            microBolusAllowed = mba,
            flatBGsDetected = EchoParser.flatBGsDetected(rt),
            activity = EchoParser.activity(consoleError),
            // DESIGN 3.2: profile.temptargetSet -> TT; the engine uses low = high = profile.target_bg
            tempTarget = if (profile.temptargetSet) TempTargetAtRun(profile.min_bg, profile.max_bg) else null,
            phone = rt,
            provenance = provenance,
            deviations = deviations,
            legacy = row.legacy,
            flags = flags,
            parabolaEcho = EchoParser.parabolaEcho(consoleError),
            rowId = raw.id
        )
    }
}
