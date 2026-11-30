package app.aaps.kusi.whatif.engine.oracle

import app.aaps.core.interfaces.aps.RT
import app.aaps.kusi.whatif.engine.EngineResult
import app.aaps.kusi.whatif.engine.WhatIfEngine
import app.aaps.kusi.whatif.input.LoopInput
import app.aaps.kusi.whatif.input.LoopInputFactory
import app.aaps.kusi.whatif.input.db.RowDecoder
import app.aaps.kusi.whatif.input.db.RowEncoder

/**
 * Route A against route B on one loop (GlueParityTest, `whatif selfcheck --oracle`): the real invoke() decides
 * the loop, its result is stored and read back exactly as a phone row, and route A replays that row. Every field
 * must be identical, with no tolerance.
 */
class OracleParity(private val oracle: InvokeOracle = InvokeOracle(), private val engine: WhatIfEngine = WhatIfEngine()) {

    class Outcome(val oracle: RT, val replay: EngineResult, val replayInput: LoopInput, val firstDiff: String?) {

        val identical: Boolean get() = firstDiff == null
    }

    fun check(input: LoopInput): Outcome {
        val o = oracle.invoke(input)
        val raw = RowEncoder.encode(1L, input.timestamp, input.utcOffsetMs, o.glucoseStatus, o.currentTemp, o.iob, o.profile, o.autosens, o.meal, o.rt)
        val replayInput = LoopInputFactory.from(RowDecoder.decode(raw), "oracle", input.build)
        val a = engine.run(replayInput)
        return Outcome(o.rt, a, replayInput, firstDiff(o.profile.variable_sens, o.rt, a))
    }

    /** Name of the first field that differs (no values: real rows are personal data). */
    fun firstDiff(variableSens: Double, o: RT, a: EngineResult): String? {
        val r = a.rt
        return when {
            variableSens != a.variableSens                     -> "variable_sens"
            o.units != r.units                                 -> "units"
            o.rate != r.rate                                   -> "rate"
            o.duration != r.duration                           -> "duration"
            o.insulinReq != r.insulinReq                       -> "insulinReq"
            o.eventualBG != r.eventualBG                       -> "eventualBG"
            o.variable_sens != r.variable_sens                 -> "RT.variable_sens"
            o.sensitivityRatio != r.sensitivityRatio           -> "sensitivityRatio"
            o.carbsReq != r.carbsReq                           -> "carbsReq"
            o.autoIsf != r.autoIsf                             -> "autoIsf"
            o.predBGs != r.predBGs                             -> "predBGs"
            o.reason.toString() != r.reason.toString()         -> "reason"
            o.consoleError != r.consoleError                   -> "consoleError"
            o.consoleLog != r.consoleLog                       -> "consoleLog"
            else                                               -> null
        }
    }
}
