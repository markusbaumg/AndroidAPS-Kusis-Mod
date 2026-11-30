package app.aaps.kusi.calmhome.model

/**
 * Facts compact (owner, 30 Nov 2026: "make them smaller and, on tap, show more information, but not in a dialog, just
 * that it lights up"; FINAL_SPEC §3, §4.2): which facts card is open. [IOB]: the IOB pill's card (last bolus, the split,
 * active carbs, the carbs trace); [TARGET]: the TT pill's card, or the modified profile's. At most one at a time.
 *
 * Pure and display only: a card shows what the screen already knows, it never changes the loop's inputs. The state lives
 * in `remember` (not saveable): a rotation, a restart or Full AAPS and back always shows the rest state.
 */
enum class FactsReveal {

    NONE, IOB, TARGET;

    /** What happens to an open card (§4.2). The fold events are non-modal: the event still does its own job */
    enum class Event {

        /** a tap on the IOB pill (or Orbit's IOB disc) */
        TAP_IOB,

        /** a tap on the TT or modified-profile pill (or Orbit's TT disc) */
        TAP_TARGET,

        /** a tap on the open card itself */
        TAP_CARD,

        BACK, ESCAPE,

        /** the auto-fold, [FactsReveal.timeoutMs] after the last touch on the pill or the card */
        TIMEOUT,

        /** a pointer down anywhere else (Insulin, Target, the curve, a row, a chip): that tap still does its job */
        POINTER_ELSEWHERE,

        /** an in-window sheet opens, the middle scrolls, the app pauses or stops */
        SHEET, SCROLL, PAUSE,

        /** the context slot changed: a row appears, changes kind, is hidden or returns, the Undo strip starts or ends */
        SLOT_CHANGED,

        /** a safety state started in the raw state ([Safety.started]) */
        SAFETY,

        /** a touch inside the open card or its pill that is not a tap: the timer starts again, the card stays */
        TOUCH_INSIDE,

        /** new data while the card is open: it updates in place, the card stays and its timer runs on */
        NEW_DATA
    }

    /** The card after [e] */
    fun on(e: Event): FactsReveal = when (e) {
        Event.TAP_IOB              -> if (this == IOB) NONE else IOB
        Event.TAP_TARGET           -> if (this == TARGET) NONE else TARGET
        Event.TOUCH_INSIDE,
        Event.NEW_DATA             -> this
        Event.TAP_CARD, Event.BACK, Event.ESCAPE, Event.TIMEOUT, Event.POINTER_ELSEWHERE, Event.SHEET, Event.SCROLL,
        Event.PAUSE, Event.SLOT_CHANGED, Event.SAFETY -> NONE
    }

    /**
     * The safety picture a card folds on (§4.2), read from the **raw** state (a hidden row still counts, CHANGE 3): a low
     * or an urgent low, glucose stale or gone, a manual bolus running, the URGENT banner (its id and time), the raw context
     * row of priority 1 to 4 ([SheetGuard.rowState]).
     */
    data class Safety(
        /** 0 none, 1 LOW, 2 URGENT LOW (the hero's range) */
        val low: Int,
        val stale: Boolean,
        val noData: Boolean,
        val bolus: Boolean,
        val banner: Pair<Any, Long>?,
        val row: SafetyState?
    ) {

        /** True when a safety state is there now that was not there [before] (or got worse: LOW to URGENT LOW) */
        fun started(before: Safety): Boolean =
            low > before.low ||
                (stale && !before.stale) ||
                (noData && !before.noData) ||
                (bolus && !before.bolus) ||
                (banner != null && banner != before.banner) ||
                (row != null && row != before.row)

        companion object {

            /** [s]: the state as mapped, [rawContext]: the context row before any dismissal (CHANGE 3) */
            fun of(s: CalmHomeState, rawContext: ContextRow? = s.rawRow): Safety = Safety(
                low = when (s.hero.range) {
                    GlucoseRange.URGENT_LOW -> 2
                    GlucoseRange.LOW        -> 1
                    else                    -> 0
                },
                stale = s.hero.kind == HeroKind.STALE,
                noData = s.hero.kind == HeroKind.NO_DATA,
                bolus = s.facts.bolusRunningTotal != null || (s.insulin as? InsulinAvailability.Locked)?.reason == InsulinLock.BOLUS_RUNNING,
                banner = s.banner?.let { it.id to it.at },
                row = SheetGuard.rowState(rawContext)
            )
        }
    }

    companion object {

        /** The auto-fold (§4.2, T's graft): 8 s after the last touch, or the time the phone recommends */
        const val TIMEOUT_MS = 8_000L

        /** How long a pill blinks lit when its card has no room ([FactsRoom] level 5) */
        const val BLINK_MS = 600L

        /**
         * The auto-fold time: [recommended] (AccessibilityManager.getRecommendedTimeoutMillis of [TIMEOUT_MS], which
         * honours "Time to take action"), none while touch exploration (TalkBack) is on
         */
        fun timeoutMs(recommended: Long?, touchExploration: Boolean): Long? =
            if (touchExploration) null else (recommended ?: TIMEOUT_MS).coerceAtLeast(TIMEOUT_MS)

        /**
         * The slot's identity (§4.2 "the context slot changes"): the kind of the row shown, or of the Undo strip; a
         * change folds the card. [strip]: the Undo strip's kind while it shows (CHANGE 3), null = none
         */
        fun slot(shown: ContextRow?, strip: Any? = null): Any? = strip?.let { "strip" to it } ?: shown?.let { it::class }
    }
}
