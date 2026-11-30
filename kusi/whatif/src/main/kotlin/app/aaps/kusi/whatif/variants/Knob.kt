package app.aaps.kusi.whatif.variants

import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
import app.aaps.core.keys.interfaces.PreferenceKey

/** How a knob enters the replay, and so how exact its what-if is (DESIGN 5.3). */
enum class KnobClass(val code: String, val title: String, val exact: Boolean) {
    A("A", "AutoISF pre-step: re-runs autoISF(), the glue, loop_smb and determine_varSMBratio", true),
    B("B", "determine_basal profile field, set after the constraint clamp", true),
    C("C", "activity: ratio recomputed from the stored category", true),
    D("D", "APPROX: exact code, but some stored inputs used the phone's value (labelled per loop where they meet)", false)
}

/** Value type of a knob. BG takes mg/dL, or a string "<n> mmol/L" / "<n> mg/dL". */
enum class KnobType { BOOLEAN, DOUBLE, INT, BG }

/** `phone:` fields a knob needs (E11 when missing; `scale` on max_iob / max_basal needs the setting, E06). */
enum class PhoneField(val yaml: String) { PATIENT_TYPE("patient_type"), MAX_BASAL_SETTING("max_basal_setting"), MAX_IOB_SETTING("max_iob_setting") }

/**
 * One setting a variant may change. Each knob is defined with the AAPS preference key enum and the
 * OapsProfileAutoIsf property (a compiled reference), so a rename upstream fails to compile and
 * KnobRegistryTest checks the rest.
 *
 * [profileField] is the property name in OapsProfileAutoIsf (null for activity knobs and the shortcuts),
 * [read] gives the value stored in a loop (for `scale` and for no-op warnings) and [write] puts a value
 * into a profile copy. [min]/[max] come from the AAPS key (or the hard limit when there is no key).
 */
class Knob(
    val name: String,
    val cls: KnobClass,
    val type: KnobType,
    val key: PreferenceKey?,
    val profileField: String?,
    val read: ((OapsProfileAutoIsf) -> Any?)?,
    val write: ((OapsProfileAutoIsf, Any) -> Unit)?,
    val min: Double?,
    val max: Double?,
    val enters: String,
    val needs: Set<PhoneField> = emptySet(),
    val note: String = ""
) {

    val numeric: Boolean get() = type != KnobType.BOOLEAN
    val keyName: String? get() = key?.key

    override fun toString(): String = "Knob($name, class ${cls.code})"
}
