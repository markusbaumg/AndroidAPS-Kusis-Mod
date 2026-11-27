package app.aaps.core.keys.kusi

import app.aaps.core.keys.interfaces.BooleanNonPreferenceKey

/**
 * KUSI: quick-launch. True once `KusiQuickLaunchMigration` has looked at the 3.4 overview button switches of this store,
 * whatever it found. It makes that migration run once: after it, `quick_launch_actions` belongs to the owner and is
 * never written by it again. Not written into a store without those switches (a fresh 4.x install).
 *
 * Exported on purpose: a settings file of this build carries it, so importing that file never converts the
 * Treatments-sheet switches of 4.x into toolbar buttons. A 3.4 file does not carry it, so its buttons are carried over
 * on an import as on the update in place.
 */
enum class KusiQuickLaunchBooleanNonKey(
    override val key: String,
    override val defaultValue: Boolean,
    override val exportable: Boolean = true
) : BooleanNonPreferenceKey {

    Migrated("kusi_quick_launch_migrated", false)
}
