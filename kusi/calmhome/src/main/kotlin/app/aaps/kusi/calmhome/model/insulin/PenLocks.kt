package app.aaps.kusi.calmhome.model.insulin

import app.aaps.core.data.model.RM
import app.aaps.kusi.calmhome.model.CalmInput
import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.InsulinLock
import app.aaps.kusi.calmhome.model.InsulinRules

/**
 * KUSI: insulin flow (MC3, ENGINEERING_PLAN §7.5). What a pen record may do. A pen dose is injected by hand, so it is
 * exempt **only** from the five locks whose reason is "the pump cannot deliver" ([PUMP_ONLY]). Every other lock (bolus
 * running, waiting for the pod, just given, starting, super bolus, clock change, not allowed, other) applies as to a
 * pump bolus, including one that a pod fault hid behind [InsulinRules]' first match. A low locks neither (owner, 30 Nov
 * 2026: [InsulinRules] has no LOW lock): a pen dose injected in a low is recorded, so AAPS counts it as active insulin.
 *
 * Computed on a copy of the input with the pump fields neutralised, so the rules themselves are [InsulinRules]'s own.
 */
object PenLocks {

    /** The locks a pen record is exempt from: the pump or pod cannot deliver */
    val PUMP_ONLY: Set<InsulinLock> = setOf(
        InsulinLock.POD_FAULT, InsulinLock.NO_POD, InsulinLock.POD_SUSPENDED, InsulinLock.DISCONNECTED, InsulinLock.PUMP_NOT_READY
    )

    fun availability(i: CalmInput, range: GlucoseRange?, loopAgeMin: Long?): InsulinAvailability =
        InsulinRules.availability(
            i.copy(
                pumpInitialized = true,
                pumpSuspended = false,
                mode = i.mode.takeUnless { it == RM.Mode.DISCONNECTED_PUMP || it == RM.Mode.SUSPENDED_BY_PUMP }
            ),
            range, podFault = false, loopAgeMin = loopAgeMin, podSuspended = false
        )
}
