package app.aaps.implementation.maintenance.migration.kusi

import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.sharedPreferences.KeyValueStore
import app.aaps.core.keys.kusi.KusiHistoryIntKey

/**
 * KUSI: carries the history days of the kusi 3.4 build (`maintenance_cleanup_days`,
 * `IntKey.MaintenanceCleanupDays` there: default 93, 7 to 93) over to the kusi setting of the port
 * (`kusi_history_keep_days`), once.
 *
 * ## What 3.4 did with it
 *
 * The daily cleanup of the kusi 3.4 build kept `max(setting, 10)` days (`KeepAliveWorker.autoCleanupKeepDays`),
 * the "cleanup" button of the maintenance screen kept the setting as it was. In stock AAPS 3.4 only the button
 * used it; the daily cleanup kept 186 days.
 *
 * ## What the port does
 *
 * AAPS 4.0.0 has no such setting, and nothing reads the old name. The kusi setting has the limits 16 to 186
 * and the default 186 (`KusiHistoryIntKey`).
 *
 * ## What this does
 *
 * When the old name is there:
 *
 * - the new name exists already: that is a choice made in the port, it wins. The old name is removed.
 * - the old value is a whole number of 1 or more: it is written to the new name, limited to 16..186. The owner's
 *   14 becomes 16, with a log line saying why. The old name is removed.
 * - the old value is a number below 1: nothing is written (the default 186 applies), the old name is removed.
 * - the old value is not a number: it is left in place with a warning and nothing is written; the default 186
 *   applies (the rule of `PreferenceMigrations.skip`: never guess).
 *
 * It runs with the other preference migrations, on every start and on every settings import, and is guarded by
 * its own data: without the old name it does nothing. On an import it therefore also takes the value of a 3.4
 * export file. A file of a stock AAPS 3.4 carries the name too when its user changed the days of the button; the
 * kusi build is not made for such a file, but the worst it does there is keep at least 16 days.
 *
 * In simple mode the 3.4 build ignored the stored value (93 days) and the port ignores the new one (186 days);
 * the value is carried over all the same, as stored.
 */
object KusiHistoryDaysMigration {

    /** `IntKey.MaintenanceCleanupDays.key` of AAPS 3.4. */
    const val OLD_KEY = "maintenance_cleanup_days"
    val NEW_KEY = KusiHistoryIntKey.KeepDays.key

    fun migrate(sp: KeyValueStore, aapsLogger: AAPSLogger) {
        if (!sp.contains(OLD_KEY)) return
        val raw = sp.getAll()[OLD_KEY]
        if (sp.contains(NEW_KEY)) {
            sp.remove(OLD_KEY)
            aapsLogger.info(LTag.CORE, "KUSI: '$NEW_KEY' is set already, '$OLD_KEY' = $raw of 3.4 removed without use")
            return
        }
        val days = asWholeNumber(raw)
        if (days == null) {
            aapsLogger.warn(LTag.CORE, "KUSI: not migrating '$OLD_KEY': not a whole number. Left in place, the history stays at the default of ${KusiHistoryIntKey.DEFAULT_DAYS} days.")
            return
        }
        sp.remove(OLD_KEY)
        if (days < 1) {
            aapsLogger.warn(LTag.CORE, "KUSI: '$OLD_KEY' = $days is not a number of days. Removed, the history stays at the default of ${KusiHistoryIntKey.DEFAULT_DAYS} days.")
            return
        }
        val kept = toKeepDays(days)
        sp.putInt(NEW_KEY, kept)
        if (kept.toLong() == days)
            aapsLogger.info(LTag.CORE, "KUSI: migrated '$OLD_KEY' = $days to '$NEW_KEY' = $kept days of history")
        else
            aapsLogger.warn(
                LTag.CORE,
                "KUSI: migrated '$OLD_KEY' = $days to '$NEW_KEY' = $kept days of history. " +
                    "Limits ${KusiHistoryIntKey.MIN_DAYS}..${KusiHistoryIntKey.MAX_DAYS}: the 14 day statistics and a 15 day sensor need ${KusiHistoryIntKey.MIN_DAYS} days."
            )
    }

    /** The days of 3.4 inside the limits of the port. */
    fun toKeepDays(days: Long): Int =
        days.coerceIn(KusiHistoryIntKey.MIN_DAYS.toLong(), KusiHistoryIntKey.MAX_DAYS.toLong()).toInt()

    /** Every form a whole number can have in the device store (typed) or in an import file (text). */
    private fun asWholeNumber(value: Any?): Long? = when (value) {
        is Int    -> value.toLong()
        is Long   -> value
        is Float  -> value.toDouble().wholeOrNull()
        is Double -> value.wholeOrNull()
        is String -> value.trim().let { it.toLongOrNull() ?: it.replace(',', '.').toDoubleOrNull()?.wholeOrNull() }
        else      -> null
    }

    private fun Double.wholeOrNull(): Long? =
        if (isFinite() && this == kotlin.math.floor(this) && this >= Int.MIN_VALUE && this <= Int.MAX_VALUE) toLong() else null
}
