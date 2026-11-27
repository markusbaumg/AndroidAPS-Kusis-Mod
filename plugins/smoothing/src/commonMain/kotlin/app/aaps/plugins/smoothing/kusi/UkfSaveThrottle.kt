package app.aaps.plugins.smoothing.kusi

import kotlin.concurrent.Volatile

/**
 * Kusi: how often the UKF smoother writes its learned state (learned R, last processed reading,
 * session, sensor change) to the preference store.
 *
 * Stock 4.x writes it after every smoothing pass with a new reading: five puts, and every put asks
 * the encrypted store for a save of the whole store (all keys serialised and encrypted, a temp file
 * written, synced and moved over the old one). Now it is written every [SAVE_EVERY_MEASUREMENTS] new
 * readings, and on every pass while the session has at most [SAVE_ALWAYS_BELOW_SESSION_COUNT]
 * readings (so the state right after a sensor change or a first start is on the disk at once). A
 * learning reset still writes at once, and the plugin writes what is unsaved when it stops.
 *
 * The filter itself does not read the store while it runs: the smoothed values, and so everything
 * the loop gets from them, are unchanged while the process lives. What changes is the state a new
 * process starts from after the old one ended without stopping the plugin (a crash, Android ending
 * the process, a reboot, and the app's own Exit, which ends the process without stopping plugins):
 * it can be up to [SAVE_EVERY_MEASUREMENTS] - 1 readings older. DOSING_REVIEW_R2.md section 2 has
 * the effect with numbers.
 *
 * Port of the kusi 3.4.2.6 commit 9426dc3c1e. Its save on the app exit (629a1a2d40) is not ported:
 * in 4.x `ConfigBuilderImpl.exitApp` sends EventAppExit and ends the process right after it, the bus
 * hands events to subscribers asynchronously, and the store writes in the background, so such a save
 * would usually never reach the disk.
 */
class UkfSaveThrottle {

    /** New readings filtered since the learned state was last written. */
    @Volatile
    var sinceSave: Int = 0
        private set

    /** True when readings were filtered after the last write. */
    val unsaved: Boolean get() = sinceSave > 0

    /**
     * Counts the [newReadings] of a pass that had new data. True when the state should be written now;
     * the caller then calls [saved] (through its save).
     *
     * @param sessionMeasurementCount the new readings of this sensor session, this pass included
     */
    fun afterPass(newReadings: Int, sessionMeasurementCount: Long): Boolean {
        sinceSave += newReadings
        return shouldSave(sinceSave, sessionMeasurementCount)
    }

    /** The learned state was just written. */
    fun saved() {
        sinceSave = 0
    }

    companion object {

        /** Write the learned state every this many new readings (stock: every reading). */
        const val SAVE_EVERY_MEASUREMENTS = 50

        /** Early in a session write on every new reading, so a restart keeps the new session. */
        const val SAVE_ALWAYS_BELOW_SESSION_COUNT = 5

        fun shouldSave(measurementsSinceSave: Int, sessionMeasurementCount: Long): Boolean =
            measurementsSinceSave >= SAVE_EVERY_MEASUREMENTS || sessionMeasurementCount <= SAVE_ALWAYS_BELOW_SESSION_COUNT
    }
}
