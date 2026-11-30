package app.aaps.kusi.whatif.engine.fakes

import app.aaps.core.data.model.TT
import app.aaps.core.interfaces.db.PersistenceLayer

/** The temp target of the loop being replayed (null: none). Only getTemporaryTargetActiveAt is answered. */
class RunPersistence : PersistenceLayer by strict<PersistenceLayer>() {

    var tt: TT? = null
    override suspend fun getTemporaryTargetActiveAt(timestamp: Long): TT? = tt
}
