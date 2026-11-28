package app.aaps.ui.kusi

/**
 * KUSI: objectives-badge. Display only.
 *
 * The port puts an "Objectives 9/10" item with a warning badge into the bottom bar of the main screen
 * while any objective is not accomplished (APS build, Objectives plugin enabled). In stock AAPS that is
 * useful: an unfinished objective blocks closed loop, SMB or automations, and the badge says why.
 *
 * This build never restricts anything through the Objectives (owner decision 27 Nov 2026,
 * `KusiObjectives.restrictionsOff = true` in `:plugins:constraints`). An unfinished objective changes
 * nothing, so the item is noise on the screen that is looked at most. With [OBJECTIVES_NEVER_RESTRICT]
 * the bottom bar never shows it, nor its badge or its spoken progress.
 *
 * Nothing else changes: the objective counts, the Objectives plugin, its constraints and its screen are
 * untouched. The screen stays reachable through Configuration (Constraints, Objectives), the search and
 * the quick-launch toolbar.
 *
 * Why a flag of its own: `:ui` must not depend on `:plugins:constraints`, so it cannot read
 * `KusiObjectives.restrictionsOff`. Rather than moving that switch (a constraints change), this flag
 * mirrors it. `KusiObjectivesBadgeTest` reads the switch's source and fails when the two disagree, so
 * restoring the stock restrictions brings the item back with them.
 */
object KusiObjectivesBadge {

    /** Mirrors the initial value of `KusiObjectives.restrictionsOff`; see the class comment. */
    const val OBJECTIVES_NEVER_RESTRICT: Boolean = true

    /**
     * Added to the port's own condition for the item (APS build, objectives left, plugin enabled with a
     * screen) in `OverviewScreen`: false while the Objectives never restrict, so the item is never drawn.
     * With restricting Objectives it is true and the port's condition alone decides, as in stock AAPS.
     */
    fun bottomBarItemAllowed(objectivesNeverRestrict: Boolean = OBJECTIVES_NEVER_RESTRICT): Boolean = !objectivesNeverRestrict
}
