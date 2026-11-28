package app.aaps.core.keys.kusi

import app.aaps.core.keys.UnitType
import app.aaps.core.keys.interfaces.IntNonPreferenceKey
import app.aaps.core.keys.interfaces.IntPreferenceKey
import app.aaps.core.keys.interfaces.TextRef

// Top level, because an enum entry cannot read the companion of its own enum while it is built.
private const val STOCK_DAYS = 186
private const val FLOOR_DAYS = 16

/**
 * KUSI: how many days of history the daily database cleanup keeps.
 *
 * AAPS 4.0.0 keeps a fixed 186 days (`PeriodicMaintenance.KEEP_DAYS`). The kusi 3.4 build had the setting
 * `maintenance_cleanup_days` (for example 14, used as at least 10). With a 1 minute CGM six months are about 268,000
 * glucose rows and as many APS results; the short history keeps the database small.
 *
 * - **Default 186 = stock.** Nothing changes for anybody who never set it. Also the value in simple mode.
 * - **At least 16 days** ([MIN_DAYS]), not the 10 of the 3.4 build. The loop itself needs far less (see
 *   DOSING_REVIEW_R3.md section 3), but two things the user looks at need more than 14:
 *   the 14 whole calendar days of the statistics and widget figures (mean glucose, HbA1c: midnight 14 days back
 *   until last midnight, read at any time of today, so up to 15 days back, plus one hour in the week after the
 *   clocks go back), and the age of a 15 day sensor (Libre 3 Plus), which is the time since its
 *   "sensor change" record.
 * - **At most 186 days** ([MAX_DAYS]): never more than stock keeps.
 *
 * A new name, not `maintenance_cleanup_days`: `KusiHistoryDaysMigration` carries a stored 3.4 value over once.
 */
enum class KusiHistoryIntKey(
    override val key: String,
    override val defaultValue: Int,
    override val min: Int,
    override val max: Int,
    override val title: TextRef,
    override val summary: TextRef? = null,
    override val defaultedBySM: Boolean = false,
    override val unitType: UnitType = UnitType.NONE
) : IntPreferenceKey {

    KeepDays(
        key = "kusi_history_keep_days",
        defaultValue = STOCK_DAYS,
        min = FLOOR_DAYS,
        max = STOCK_DAYS,
        title = TextRef.Literal("Keep history (kusi)"),
        summary = TextRef.Literal(
            "Days of history the daily database cleanup keeps. Stock AAPS: 186. " +
                "With a 1 minute CGM a shorter history keeps the database small. " +
                "At least 16 days, for the 14 day statistics and a 15 day sensor."
        ),
        defaultedBySM = true,
        unitType = UnitType.DAYS
    );

    companion object {

        /** `PeriodicMaintenance.KEEP_DAYS` of AAPS 4.0.0 (6 x 31). Pinned against it by `KusiHistoryKeepTest`. */
        const val DEFAULT_DAYS = STOCK_DAYS
        const val MIN_DAYS = FLOOR_DAYS
        const val MAX_DAYS = STOCK_DAYS
    }
}

/**
 * KUSI: the history days the last cleanup pass ran with, 0 when no pass has stored it yet. `KusiHistoryKeep`
 * needs it to tell "the setting was lowered" from "the clock jumped forward".
 *
 * State of this phone's database, not a setting: not exported.
 */
enum class KusiHistoryIntNonKey(
    override val key: String,
    override val defaultValue: Int,
    override val exportable: Boolean = false
) : IntNonPreferenceKey {

    LastKeepDays("kusi_history_last_keep_days", 0)
}
