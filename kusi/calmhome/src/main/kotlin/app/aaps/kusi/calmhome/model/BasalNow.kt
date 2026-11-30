package app.aaps.kusi.calmhome.model

/**
 * What the pump delivers as basal now, as one value (C "Orbit" with satellites, 30 Nov 2026: the BASAL disc). One model
 * for the disc and the Loop sheet's pump line ([of]), so the disc never shows a number the pump line contradicts (spec
 * check M3). Display only: read from the state the mapper already built, never computed for the loop.
 */
sealed interface BasalNow {

    /** The pump delivers nothing: a stopped pump (pod fault, delivery off) or a disconnected one. "0", never dimmed */
    data object Stopped : BasalNow

    /** A temp basal runs (also while the loop is paused or the pod is not reached: the pod runs on what it was told) */
    data class Temp(val rate: Double) : BasalNow

    /** Not known: no APS on this phone, no profile, or the pump not initialized. "–", never "0" */
    data object Unknown : BasalNow

    /** No temp basal: the profile basal runs */
    data class Profile(val rate: Double) : BasalNow

    companion object {

        /**
         * The pump line's order (LoopSheets.pumpNowText, spec check M3), in this order:
         * 1. stopped or disconnected → [Stopped];
         * 2. a temp basal runs → [Temp];
         * 3. no APS, no profile or the pump not initialized → [Unknown];
         * 4. otherwise → [Profile].
         */
        fun of(title: LoopStatusTitle?, tempBasal: TempBasalNow?, profileBasal: Double?, pumpInitialized: Boolean): BasalNow = when {
            title == LoopStatusTitle.STOPPED || title == LoopStatusTitle.DISCONNECTED -> Stopped
            tempBasal != null                                                        -> Temp(tempBasal.rate)
            title == null || title == LoopStatusTitle.NO_APS || profileBasal == null || !pumpInitialized -> Unknown
            else                                                                     -> Profile(profileBasal)
        }

        /** The rate the disc shows, U/h; null = unknown ("–") */
        fun rate(b: BasalNow): Double? = when (b) {
            Stopped     -> 0.0
            is Temp     -> b.rate
            Unknown     -> null
            is Profile  -> b.rate
        }
    }
}
