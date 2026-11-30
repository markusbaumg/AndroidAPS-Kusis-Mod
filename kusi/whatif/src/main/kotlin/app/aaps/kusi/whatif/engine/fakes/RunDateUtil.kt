package app.aaps.kusi.whatif.engine.fakes

import app.aaps.core.interfaces.utils.DateUtil

/** The clock of the loop being replayed: now() is the run time, everything else is strict. */
class RunDateUtil : DateUtil by strict<DateUtil>() {

    var nowMillis = 0L
    override fun now(): Long = nowMillis
}
