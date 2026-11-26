package app.aaps.kusi.widget

import java.util.concurrent.atomic.AtomicBoolean

/**
 * Holds kusi widget updates back while no display is on (nobody can see a widget then); the skipped update runs as
 * soon as a display turns on. Same rule as the stock widgets' ScreenOffGate, which is internal to :ui.
 */
class KusiScreenGate {

    private val pending = AtomicBoolean(false)

    /** true = update now; false = kept for [displayTurnedOn] */
    fun request(displayOn: Boolean): Boolean {
        if (displayOn) {
            pending.set(false)
            return true
        }
        pending.set(true)
        return false
    }

    /** true = an update was held back and must run now */
    fun displayTurnedOn(): Boolean = pending.getAndSet(false)
}
