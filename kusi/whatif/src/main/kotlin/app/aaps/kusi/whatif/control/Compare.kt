package app.aaps.kusi.whatif.control

import app.aaps.core.interfaces.aps.RT
import app.aaps.kusi.whatif.engine.EngineResult
import app.aaps.kusi.whatif.input.EchoParser
import app.aaps.kusi.whatif.input.EraKind
import app.aaps.kusi.whatif.input.LoopInput
import kotlin.math.abs
import kotlin.math.roundToLong

/** The compared columns (DESIGN 6.2). [preStep] columns are gated for CROSS_VERSION rows too. */
enum class Column(val label: String, val gated: Boolean, val preStep: Boolean) {
    UNITS("units", true, false),
    RATE("rate", true, false),
    DURATION("duration", true, false),
    INSULIN_REQ("insulinReq", true, false),
    EVENTUAL_BG("eventualBG", true, false),
    VARIABLE_SENS("variable_sens", true, true),
    SENSITIVITY_RATIO("sensitivityRatio", true, false),
    CARBS_REQ("carbsReq", true, false),
    CARBS_REQ_WITHIN("carbsReqWithin", true, false),
    AUTOISF_FACTORS("autoIsf factors", true, false),
    IOB_TH_EFFECTIVE("iobThEffective", true, false),
    SMB_ON("smbOn/smbOffReason", true, false),
    LOOP_LEVEL("loop power level", true, true),
    SMB_RATIO("SMB ratio (2 dp)", true, true),
    PRINTED_FACTORS("printed factors (3.4)", false, true),
    REASON("reason", false, false),
    CONSOLE_ERROR("consoleError", false, false),
    CONSOLE_LOG("consoleLog", false, false),
    PRED_BGS("predBGs", false, false);
}

/** Per-column result of one loop: true equal, false different; columns that do not apply are absent. */
class ControlRow(val input: LoopInput, val columns: Map<Column, Boolean>) {

    val era: EraKind get() = input.build.kind
    val crossVersion: Boolean get() = era == EraKind.CROSS_VERSION

    /** Columns that decide this row's status: all gated ones, only the pre-step ones for CROSS_VERSION. */
    fun gatedColumns(): Map<Column, Boolean> = columns.filterKeys { it.gated && (!crossVersion || it.preStep) }

    val gatedOk: Boolean get() = gatedColumns().values.all { it }
    val firstDiff: Column? get() = gatedColumns().entries.firstOrNull { !it.value }?.key
}

/** Phone vs replay, per column (DESIGN 6.2). The phone's values are the stored RT and profile. */
object Compare {

    fun row(input: LoopInput, replay: EngineResult): ControlRow {
        val phone = input.phone ?: return ControlRow(input, emptyMap())
        val r = replay.rt
        val out = LinkedHashMap<Column, Boolean>()
        val cross = input.build.kind == EraKind.CROSS_VERSION
        val consoleError = phone.consoleError ?: emptyList()

        // pre-step (all eras)
        out[Column.VARIABLE_SENS] = close(input.profile.variable_sens, replay.variableSens, Tolerances.VARIABLE_SENS)
        EchoParser.expectedLoopLevel(consoleError, input.microBolusAllowed)?.let { out[Column.LOOP_LEVEL] = it == replay.loopWantedSmb }
        EchoParser.smbRatio2(consoleError)?.let { out[Column.SMB_RATIO] = close(it, r2(replay.smbRatio), Tolerances.SMB_RATIO_2DP) }
        if (cross) {
            val printed = EchoParser.printedFactors(consoleError)
            if (printed.any) out[Column.PRINTED_FACTORS] = printed == EchoParser.printedFactors(replay.prestepLines)
        }

        // decision
        out[Column.UNITS] = close(phone.units, r.units, Tolerances.UNITS)
        out[Column.RATE] = close(phone.rate, r.rate, Tolerances.RATE)
        out[Column.DURATION] = phone.duration == r.duration
        out[Column.INSULIN_REQ] = close(phone.insulinReq, r.insulinReq, Tolerances.INSULIN_REQ)
        out[Column.EVENTUAL_BG] = close(phone.eventualBG, r.eventualBG, Tolerances.EVENTUAL_BG)
        out[Column.SENSITIVITY_RATIO] = close(phone.sensitivityRatio, r.sensitivityRatio, Tolerances.SENSITIVITY_RATIO)
        out[Column.CARBS_REQ] = phone.carbsReq == r.carbsReq
        out[Column.CARBS_REQ_WITHIN] = phone.carbsReqWithin == r.carbsReqWithin
        phone.autoIsf?.let { p ->
            val q = replay.factors
            out[Column.AUTOISF_FACTORS] = listOf(p.acceIsf to q.acceIsf, p.bgIsf to q.bgIsf, p.ppIsf to q.ppIsf, p.duraIsf to q.duraIsf, p.finalIsf to q.finalIsf)
                .all { (a, b) -> close(a, b, Tolerances.FACTOR) }
            out[Column.IOB_TH_EFFECTIVE] = close(p.iobThEffective, q.iobThEffective, Tolerances.FACTOR)
            out[Column.SMB_ON] = p.smbOn == q.smbOn && p.smbOffReason == q.smbOffReason
        }

        // info only
        out[Column.REASON] = phone.reason.toString() == r.reason.toString()
        out[Column.CONSOLE_ERROR] = phone.consoleError == r.consoleError
        out[Column.CONSOLE_LOG] = phone.consoleLog == r.consoleLog
        out[Column.PRED_BGS] = phone.predBGs == r.predBGs
        return ControlRow(input, out)
    }

    /** Null-aware; NaN equals NaN (rtJson keeps them). */
    fun close(a: Double?, b: Double?, tol: Double): Boolean = when {
        a == null || b == null -> a == b
        a.isNaN() || b.isNaN() -> a.isNaN() && b.isNaN()
        else                   -> a == b || abs(a - b) <= tol
    }

    fun r2(v: Double): Double = if (v.isFinite()) (v * 100).roundToLong() / 100.0 else v

    /** Every decision field identical (oracle parity, golden): no tolerance. */
    fun sameDecision(a: RT, b: RT): Boolean =
        a.units == b.units && a.rate == b.rate && a.duration == b.duration && a.insulinReq == b.insulinReq && a.eventualBG == b.eventualBG &&
            a.variable_sens == b.variable_sens && a.sensitivityRatio == b.sensitivityRatio && a.carbsReq == b.carbsReq && a.carbsReqWithin == b.carbsReqWithin && a.autoIsf == b.autoIsf &&
            a.reason.toString() == b.reason.toString() && a.consoleError == b.consoleError && a.predBGs == b.predBGs
}
