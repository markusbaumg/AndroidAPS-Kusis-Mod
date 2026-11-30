package app.aaps.kusi.whatif

import app.aaps.core.interfaces.aps.RT
import app.aaps.kusi.whatif.engine.EngineResult
import app.aaps.kusi.whatif.engine.WhatIfEngine
import app.aaps.kusi.whatif.input.db.RowDecoder
import java.util.Locale
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/** DESIGN 4.6: no hidden state between runs; the order of the loops never changes a result. */
class DeterminismTest {

    private fun text(r: EngineResult): String =
        RowDecoder.rtJson.encodeToString(RT.serializer(), r.rt) + String.format(Locale.ROOT, "|%s|%s|%s|%s", r.variableSens, r.loopWantedSmb, r.smbRatio, r.iobThEffective)

    @Test
    fun shuffledOrderAndFreshEnginesGiveIdenticalOutput() {
        val inputs = Fixtures.replayInputs
        val inOrder = WhatIfEngine().let { e -> inputs.associate { it.key to text(e.run(it)) } }
        val shuffled = WhatIfEngine().let { e -> inputs.shuffled(Random(7)).associate { it.key to text(e.run(it)) } }
        val fresh = inputs.associate { it.key to text(WhatIfEngine().run(it)) }
        assertEquals(inOrder, shuffled)
        assertEquals(inOrder, fresh)
    }

    @Test
    fun aRunNeverChangesItsInput() {
        val input = Fixtures.replayInputs[3]
        val before = input.copy(iob = input.iobCopy(), profile = input.profile.copy(), currentTemp = input.currentTemp.copy(), meal = input.meal.copy(), autosens = input.autosens.copy())
        WhatIfEngine().run(input)
        assertEquals(before, input)
    }
}
