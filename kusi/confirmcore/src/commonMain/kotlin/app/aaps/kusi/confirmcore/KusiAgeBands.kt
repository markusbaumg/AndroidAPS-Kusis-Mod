// KUSI: one look on every surface (HW11). The one table of glucose-age and loop-age bands and their colour level,
// shared by the phone (home widget, lock widget, Calm home) and the watch (Halo, Glass, Orbit). Lives in
// :kusi:confirmcore because that is the one pure-Kotlin module both apps already link. Display only.
package app.aaps.kusi.confirmcore

/**
 * KUSI HW11: how old glucose and a late loop look, the same on every kusi surface. Each surface maps [Level] to its
 * own palette (NORMAL = its quiet text colour, WARN = its amber, ALERT = its red) and draws the band in its own shape,
 * but the minute where a colour starts is this table's, and colour is never the only carrier (a word, a strike, an age).
 *
 * | Age (whole minutes) | Glucose                                              | Loop (since its last run)   |
 * |---------------------|------------------------------------------------------|-----------------------------|
 * | 0 to 5              | NORMAL: current                                      | NORMAL                      |
 * | 6 to 11             | WARN: the age shows, amber ("look soon")             | WARN: amber, "late"         |
 * | 12 to 14            | ALERT: old (no range colour, no arrow), age in red   | WARN                        |
 * | 15 to 29            | ALERT                                                | ALERT: red, "not running"   |
 * | 30 and more         | ALERT: no data ("– –" / "no data since"), red        | ALERT                       |
 * | no reading / run    | ALERT (glucose)                                      | unknown: grey, never "OK"   |
 *
 * The rule is the strictest one the surfaces had before (the watch faces' and the lock widget's), so no surface shows
 * an old value or a late loop later than before; the home widget's and Calm home's age only turned amber sooner and
 * the home widget's old age red sooner. Before HW11 the home widget's age stayed grey up to 11 minutes and amber from
 * 12 (red only on the watch and the lock widget), and Calm home's 6 to 11 minute age stayed grey.
 *
 * DISPLAY ONLY. The locks that also start at 12 minutes keep their own constants on purpose, so a change of this
 * table can never move a lock as a side effect; tests pin them equal to it: the widget's stale lock
 * (WidgetLogic.STALE_MS), the watch bolus ball (BolusRequestGuard.DATA_FRESH_MS), the confirm warning
 * ([KusiConfirmBuilder.STALE_MIN]) and Calm home's loop-late "AAPS dialogs only" (LoopWords.RED_MIN). Also pinned:
 * the minute from which Calm home's row counts as no data and a dismissed row comes back (RowDismiss.NO_DATA_MIN). The watch's
 * FaceState.DATA_FRESH_MS reads this table, but it only feeds the phone-link display; the watch ball's lock is
 * BolusRequestGuard.DATA_FRESH_MS with its own constant.
 */
object KusiAgeBands {

    /** Colour level of an age: the surface's quiet text, its amber, its red. */
    enum class Level { NORMAL, WARN, ALERT }

    /** Glucose: the age shows and turns amber from here. */
    const val GLUCOSE_WARN_MIN = 6L

    /** Glucose: old from here (no range colour, no arrow, no forecast; the age or the warning in red). */
    const val GLUCOSE_OLD_MIN = 12L

    /** Glucose: no data from here (the value is not shown as a value any more). */
    const val GLUCOSE_NONE_MIN = 30L

    /** Loop: late (amber) from here. */
    const val LOOP_WARN_MIN = 6L

    /** Loop: not running (red) from here; the loop watchdog's default. */
    const val LOOP_ALERT_MIN = 15L

    /** Colour level of a glucose reading [ageMin] whole minutes old; null = no reading at all. */
    fun glucoseLevel(ageMin: Long?): Level = when {
        ageMin == null               -> Level.ALERT
        ageMin >= GLUCOSE_OLD_MIN    -> Level.ALERT
        ageMin >= GLUCOSE_WARN_MIN   -> Level.WARN
        else                         -> Level.NORMAL
    }

    /** Colour level of a loop last run [ageMin] whole minutes ago; null = no run known (grey, never NORMAL or red). */
    fun loopLevel(ageMin: Long?): Level? = when {
        ageMin == null               -> null
        ageMin >= LOOP_ALERT_MIN     -> Level.ALERT
        ageMin >= LOOP_WARN_MIN      -> Level.WARN
        else                         -> Level.NORMAL
    }
}
