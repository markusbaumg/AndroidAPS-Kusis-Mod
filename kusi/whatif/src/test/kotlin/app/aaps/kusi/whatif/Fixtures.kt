package app.aaps.kusi.whatif

import app.aaps.kusi.whatif.engine.oracle.InvokeOracle
import app.aaps.kusi.whatif.golden.SyntheticExport
import app.aaps.kusi.whatif.golden.SyntheticLoops
import app.aaps.kusi.whatif.input.LoopInput
import app.aaps.kusi.whatif.input.LoopInputFactory
import app.aaps.kusi.whatif.input.db.RawRow
import app.aaps.kusi.whatif.input.db.RowDecoder

/** Shared synthetic data (fabricated, no personal values): loops, the rows the real invoke() wrote for them, and those rows read back. */
object Fixtures {

    /** Four loops of each scenario. */
    val loops: List<LoopInput> by lazy { SyntheticLoops.generate(SyntheticLoops.Scenario.entries.size * 4) }

    /** apsResults rows as APSResult.toDb() writes them, decided by the real invoke(). */
    val rows: List<RawRow> by lazy { SyntheticExport.rows(loops, InvokeOracle()) }

    /** The rows read back like a phone export (what route A replays). */
    val replayInputs: List<LoopInput> by lazy { rows.map { LoopInputFactory.from(RowDecoder.decode(it), "fixture", SyntheticLoops.SYNTHETIC_ERA) } }
}
