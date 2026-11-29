package app.aaps.kusi.calmhome.model

/**
 * The pod segment shows the most important pod fact, not always the time left (Loop adoption 1). Pure, display only;
 * every threshold is AAPS's own (the status-light reservoir levels, the pump-unreachable notification), none is Calm
 * home's. First match wins:
 *
 * | # | condition | segment | tone |
 * |---|---|---|---|
 * | 1 | pod fault (OMNIPOD_POD_FAULT) | Pod Fault | red |
 * | 2 | no active pod (a patch pump not initialized, AAPS started) | Pod None | red |
 * | 3 | AAPS's pump-unreachable notification (AlertsPumpUnreachableThreshold) | Pod Not reached | red |
 * | 4 | the pump reports delivery suspended | Pod Suspended | red |
 * | 5 | reservoir 0 U | Pod Empty | red |
 * | 6 | reservoir at or below the status light's critical level (`statuslights_res_critical`) | Pod 4 U | red |
 * | 7 | reservoir at or below the status light's warning level (`statuslights_res_warning`) | Pod 18 U | amber |
 * | 8 | otherwise | the time left, amber / red at the stock levels, quiet (text2) before | |
 *
 * A "50+" pod ([Reservoir.atLeast]: a Dash reads its maximum) is never low, otherwise the stock warning level of 80 U
 * would make every new pod amber.
 */
object PodRules {

    data class Input(
        val patchPump: Boolean,
        val fault: Boolean,
        /** the pump driver reports initialized (a patch pump: a pod is active); unknown before AAPS has started */
        val pumpInitialized: Boolean,
        val appInitialized: Boolean,
        /** AAPS posted its pump-unreachable notification */
        val notReached: Boolean,
        val suspended: Boolean,
        val reservoir: Reservoir?,
        /** IntKey.OverviewResWarning / OverviewResCritical, U */
        val resWarningU: Int,
        val resCriticalU: Int
    )

    fun problem(i: Input): PodProblem? {
        val r = i.reservoir?.takeIf { !it.atLeast }
        return when {
            i.fault                                                   -> PodProblem.FAULT
            i.patchPump && i.appInitialized && !i.pumpInitialized     -> PodProblem.NONE
            i.notReached                                              -> PodProblem.NOT_REACHED
            i.suspended                                               -> PodProblem.SUSPENDED
            r != null && r.units <= 0.0                               -> PodProblem.EMPTY
            r != null && r.units <= i.resCriticalU                    -> PodProblem.RESERVOIR_CRITICAL
            r != null && r.units <= i.resWarningU                     -> PodProblem.RESERVOIR_LOW
            else                                                      -> null
        }
    }
}
