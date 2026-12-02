package app.aaps.kusi.calmhome.model

import app.aaps.kusi.confirmcore.KusiAgeBands

/**
 * What the home screen leaves out while all is well (redesign 29 Nov 2026, BRIEF §1–§3: "The calm mode needs to be
 * calm"). Pure and display only: it never changes what [CalmStateMapper] decides, only where a line is drawn or whether
 * a quiet line is drawn at all. Abnormal states keep every DESIGN_AND_PLAN §7 item.
 *
 * - The line under the number: no "In range" word (in range = no word; every other range keeps its word), no delta
 *   (a tap on the number opens Glance, which shows it: "+0,1 in 5 min"), and the reading's age only from
 *   [AGE_SHOWN_FROM_MIN] ("8 min ago"); FROZEN keeps its one age at any age (re-panel 1603, §11.7). Stale and missing
 *   glucose keep their pill and "last reading 14:12". URGENT LOW's pill sits inside its filled block (D/SPEC R2.2 #9),
 *   not under it.
 * - The loop line: in normal operation (the loop adds, holds or lowers basal) it is not on the home screen; the Loop
 *   segment says the loop is fine and the Loop status sheet says what it does. In an abnormal state "what the pump
 *   delivers now" stays, as the foot line of the context row ([LinePlace.IN_ROW]), or under the number when no row
 *   can carry it ([LinePlace.UNDER_HERO]).
 */
object CalmQuiet {

    /**
     * The reading's age appears under the number from this many minutes, in amber (KUSI HW11: the one table of every
     * surface, [KusiAgeBands]); the stale treatment takes over at 12
     */
    const val AGE_SHOWN_FROM_MIN = KusiAgeBands.GLUCOSE_WARN_MIN

    /** Where the loop line is drawn */
    enum class LinePlace { NONE, UNDER_HERO, IN_ROW }

    /**
     * The state word under the number: none in range (P3), none for URGENT LOW while [hero] draws it inside its filled
     * block ([HeroKind.URGENT_BLOCK], D/SPEC R2.2 #9: block, number and pill are one filled object), every other word
     * as it is
     */
    fun word(meta: Meta, hero: Hero? = null): StateWord? = meta.word?.takeIf {
        it != StateWord.IN_RANGE && !(it == StateWord.URGENT_LOW && hero?.kind == HeroKind.URGENT_BLOCK)
    }

    /**
     * The fresh reading's age in whole minutes when it is shown ([AGE_SHOWN_FROM_MIN] or older; FROZEN at any age, its
     * meta line keeps the one age, §11.7), else null
     */
    fun age(meta: Meta): Long? = meta.ageMinutes?.takeIf { it >= AGE_SHOWN_FROM_MIN || meta.word == StateWord.FROZEN }

    /**
     * KUSI HW11: a fresh reading's age [minutes] old is drawn in amber (the table's WARN band, 6 to 11 min), as on the
     * watch faces and both widgets; under 6 min (a FROZEN reading's age, Orbit's and Glass's "1 min") it stays text2. Old
     * and missing glucose never reach here: they show "last reading 14:12" with the red strike and the red row.
     */
    fun ageAmber(minutes: Long?): Boolean = minutes != null && KusiAgeBands.glucoseLevel(minutes) == KusiAgeBands.Level.WARN

    /** The lines the loop says in normal operation (adding, holding or lowering basal) */
    fun isBasalLine(line: LoopLine?): Boolean =
        line is LoopLine.AddingInsulin || line is LoopLine.StoppedBasal || line is LoopLine.LoweredBasal

    /**
     * The rows that carry a foot line: every row that says something is wrong. A running or just-finished bolus, the
     * stock eat reminder and the quiet "In range 24 h" do not (they are not abnormal for the loop).
     */
    fun rowCarriesFoot(row: ContextRow?): Boolean = when (row) {
        null,
        is ContextRow.BolusRunning,
        is ContextRow.BolusDone,
        ContextRow.EatReminder,
        is ContextRow.InRange24h -> false

        else                     -> true
    }

    /**
     * Nothing says something is wrong: no banner, and no row, or only a row that is not abnormal. The raw row (CHANGE 3):
     * a hidden LOW still is not calm, so its foot line moves under the number ([linePlace]) instead of vanishing
     */
    fun calm(state: CalmHomeState): Boolean = state.banner == null && !rowCarriesFoot(state.rawRow)

    /**
     * Where [CalmHomeState.loopLine] is drawn:
     * - none without a line;
     * - none for a basal line while the screen is calm, and none for a basal line while no insulin flows (pod fault,
     *   pump stopped: "the loop is adding insulin" would contradict the banner);
     * - none for "Pump: temp basal … · then normal basal" ([LoopLine.PumpNow]) while no insulin flows: in the window
     *   where AAPS has posted the pod fault but the running mode has not switched yet, it would contradict the banner's
     *   "insulin stopped" (safety review minor 1);
     * - in the context row when the row shown carries a foot line (a hidden row's line goes under the number);
     * - else under the number (open loop, LGS, loop disabled, a mode behind a running bolus).
     */
    fun linePlace(state: CalmHomeState): LinePlace {
        val line = state.loopLine ?: return LinePlace.NONE
        return when {
            isBasalLine(line) && (calm(state) || state.noInsulinFlowing) -> LinePlace.NONE
            line is LoopLine.PumpNow && state.noInsulinFlowing           -> LinePlace.NONE
            rowCarriesFoot(state.context)                                -> LinePlace.IN_ROW
            else                                                         -> LinePlace.UNDER_HERO
        }
    }
}
