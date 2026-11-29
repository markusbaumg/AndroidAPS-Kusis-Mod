package app.aaps.kusi.calmhome.model

/**
 * The light rule of the redesign (29 Nov 2026, D "Family", RESULT.md: "a lit number always means fresh and fine"): the
 * number is lit (pale-mint digits, the tiny glow behind them, the soft bloom, the mint arrow and the now-dot's halo)
 * only while the number is the whole story. Everything else is [Light.UNLIT]: neutral digits in range, the range colour
 * out of range, no glow, no bloom, no mint.
 *
 * One pure function of the state the screen draws, so the hero, the backdrop and the curve can never disagree. Display
 * only: it reads [CalmHomeState] and changes nothing [CalmStateMapper] decides.
 *
 * Lit only when all of these hold ([Out] names the first one that fails):
 * - a fresh number ([HeroKind.NUMBER]): not stale, no data, LOW or URGENT LOW;
 * - not frozen (re-panel 1603: AAPS flags the readings flat);
 * - in range (above range and HIGH are not "all well");
 * - younger than [FRESH_MAX_MIN] minutes (the graft from B: the light goes out when "8 min ago" appears);
 * - the readings and the delivery are trusted (no grey arrow: insulin flows, BG quality OK);
 * - no URGENT banner (pod fault, pod not reached, loop not running, …);
 * - no context row, or only the quiet "In range 24 h" row (D/SPEC R2.1: the light goes out as soon as a row is the
 *   focal point: a running or just-finished bolus, loop not running, pod suspended, pump not reached, carbs, paused, …);
 * - AAPS does not ask for carbs: after the OK on "Carbs needed" ([CarbsAck]) the row is gone and the screen is calm,
 *   but the number stays unlit while AAPS's carbsReq is above 0 (the row state [SafetyState.ROW_CARBS] holds);
 * - no loop line under the number (open loop, LGS, loop disabled, a mode behind a higher row);
 * - the loop is running on time ([Tone.OK]) or the loop is not this phone's (a client phone, [LoopStatusTitle.NO_APS]);
 * - nothing red in row 1: no pod problem in red (fault, no pod, not reached, suspended, empty, reservoir critical), no
 *   "stops 02:40", no pod or sensor past its life;
 * - the pump can deliver: Insulin is not locked for a device reason (AAPS still starting, a tube pump not initialized,
 *   no pod, pod fault or suspended, disconnected, a widget lock no rule names), so a tube pump that row 1 cannot name
 *   never looks "all well" (safety review nit 6).
 *
 * Left lit on purpose (reminders, not a state of glucose or the loop): an amber reservoir or device-life warning, unread
 * notes that are not URGENT, a running temp target, a profile switch, "1,00 U · 2 min ago" on the Insulin button.
 */
object CalmLight {

    /** The reading must be younger than this (the age line under the number starts here, [CalmQuiet.AGE_SHOWN_FROM_MIN]) */
    const val FRESH_MAX_MIN = CalmQuiet.AGE_SHOWN_FROM_MIN

    enum class Light { LIT, UNLIT }

    /** Why the light is out: the first rule that fails, in the order of the class comment */
    enum class Out {
        STALE, NO_DATA, LOW, URGENT_LOW, FROZEN, NOT_IN_RANGE, READING_AGE, NOT_TRUSTED, BANNER, ROW, CARBS, LOOP_LINE, LOOP, ROW1_RED, PUMP
    }

    /** The Insulin locks that say the pump cannot deliver (or AAPS cannot tell yet): the light is out */
    private val DEVICE_LOCKS = setOf(
        InsulinLock.STARTING, InsulinLock.NO_POD, InsulinLock.PUMP_NOT_READY, InsulinLock.POD_FAULT, InsulinLock.POD_SUSPENDED,
        InsulinLock.DISCONNECTED, InsulinLock.OTHER
    )

    fun of(state: CalmHomeState): Light = if (out(state) == null) Light.LIT else Light.UNLIT

    fun lit(state: CalmHomeState): Boolean = of(state) == Light.LIT

    /** The first reason the light is out, null = lit */
    fun out(state: CalmHomeState): Out? {
        val hero = state.hero
        return when {
            hero.kind == HeroKind.STALE                                 -> Out.STALE
            hero.kind == HeroKind.NO_DATA || hero.glucoseMgdl == null   -> Out.NO_DATA
            hero.kind == HeroKind.LOW_TILE                              -> Out.LOW
            hero.kind == HeroKind.URGENT_BLOCK                          -> Out.URGENT_LOW
            hero.frozen                                                 -> Out.FROZEN
            hero.range != GlucoseRange.IN_RANGE                         -> Out.NOT_IN_RANGE
            state.meta.ageMinutes.let { it == null || it >= FRESH_MAX_MIN } -> Out.READING_AGE
            hero.arrowGrey || state.noInsulinFlowing                    -> Out.NOT_TRUSTED
            state.banner != null                                        -> Out.BANNER
            state.context != null && state.context !is ContextRow.InRange24h -> Out.ROW
            SafetyState.ROW_CARBS in state.rowStates                    -> Out.CARBS
            CalmQuiet.linePlace(state) == CalmQuiet.LinePlace.UNDER_HERO -> Out.LOOP_LINE
            !loopFine(state)                                            -> Out.LOOP
            row1Red(state.capsule)                                      -> Out.ROW1_RED
            deviceLocked(state.insulin)                                 -> Out.PUMP
            else                                                        -> null
        }
    }

    /** The loop runs on time, or it is not this phone's loop (a client phone shows "–" in grey) */
    private fun loopFine(state: CalmHomeState): Boolean =
        state.capsule.loop.tone == Tone.OK || (state.capsule.loop.tone == Tone.GREY && state.loopStatus?.title == LoopStatusTitle.NO_APS)

    private fun deviceLocked(insulin: InsulinAvailability): Boolean = insulin is InsulinAvailability.Locked && insulin.reason in DEVICE_LOCKS

    /** A red word in row 1 besides the loop: a pod problem in red, the Dash's end time, a pod or sensor past its life */
    private fun row1Red(capsule: Capsule): Boolean {
        val pod = capsule.pod
        val podRed = pod != null && (pod.problem?.tone == Tone.RED || pod.stopsAt != null || pod.life?.level == DeviceLife.Level.CRITICAL)
        val sensorRed = capsule.sensor?.level == DeviceLife.Level.CRITICAL
        return podRed || sensorRed
    }
}
