package app.aaps.plugins.constraints.objectives.kusi

/**
 * KUSI: objectives-off.
 *
 * Owner decision (27 Nov 2026): this personal build never restricts the loop through the Objectives.
 * The owner has run AAPS in closed loop for three years; the Objectives are a learning path for new users.
 *
 * Why it is needed at all: Objective progress is device state. An in-place update keeps it, but a fresh
 * install followed by a settings import does not bring it, and the app then blocks closed loop, SMB and
 * automations until the Objectives are worked through again.
 *
 * With [restrictionsOff] every Objectives constraint returns its input unchanged. Nothing else changes:
 * the Objectives screen still shows the stored progress, and all other constraint plugins (Safety, max IOB,
 * max basal, pump limits, BG quality) apply as before.
 *
 * To restore stock behaviour set the initial value to false. It is a variable only so that the stock
 * Objectives tests can still exercise the stock restrictions; production code never writes it.
 */
object KusiObjectives {

    @Volatile var restrictionsOff: Boolean = true
}
