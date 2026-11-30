package app.aaps.kusi.whatif.variants

import app.aaps.core.interfaces.utils.HardLimits
import app.aaps.kusi.whatif.engine.ConstraintClamp
import app.aaps.kusi.whatif.engine.KnobChange
import app.aaps.kusi.whatif.engine.LoopSettings
import app.aaps.kusi.whatif.engine.PhoneSettings
import app.aaps.kusi.whatif.engine.Settings
import app.aaps.kusi.whatif.input.LoopInput
import app.aaps.kusi.whatif.report.LoopRecord
import app.aaps.kusi.whatif.report.PhoneMismatch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A variant resolved for one loop: the changes of the matching rules (a later rule wins) and which rules matched. */
class CompiledLoop(val changes: List<KnobChange>, val rules: List<Int>, val overlap: Boolean) {

    val matched: Boolean get() = rules.isNotEmpty()

    companion object {

        val NONE = CompiledLoop(emptyList(), emptyList(), false)
    }
}

/** What a variant does to one loop, before the engine runs (shared by `run`, `check` and `show`). */
class VariantSettings(val compiled: CompiledLoop, val settings: LoopSettings?, val changedKnobs: Set<String>, val smbSwitchWithoutUseSmb: Boolean) {

    /** In the window: a rule matched and at least one of its knobs applies to this loop (DESIGN 5.2). */
    val inWindow: Boolean get() = settings != null && settings.applied.isNotEmpty()
}

/** Resolves variants per loop (DESIGN 5.2) and checks the `phone:` block against the stored loops (E12). */
object VariantCompiler {

    fun compile(variant: Variant, input: LoopInput, zone: ZoneId): CompiledLoop {
        val local = Instant.ofEpochMilli(input.timestamp).atZone(zone).toLocalDateTime()
        val hasTt = input.tempTarget != null
        val matched = variant.rules.filter { it.window.matches(local, hasTt) }
        if (matched.isEmpty()) return CompiledLoop.NONE
        val byKnob = LinkedHashMap<Knob, KnobChange>()
        var overlap = false
        for (r in matched) for (c in r.changes) {
            if (byKnob.remove(c.knob) != null) overlap = true
            byKnob[c.knob] = KnobChange(c.knob, c.op, c.value)
        }
        return CompiledLoop(byKnob.values.toList(), matched.map { it.index }, overlap)
    }

    /** Compiles [variant] for [input] and builds its settings; null settings when no rule matches. */
    fun settings(variant: Variant, input: LoopInput, zone: ZoneId, phone: PhoneSettings): VariantSettings {
        val compiled = compile(variant, input, zone)
        if (!compiled.matched) return VariantSettings(compiled, null, emptySet(), false)
        val s = Settings.build(input, compiled.changes, phone)
        val changed = compiled.changes.map { it.knob }.filter { it.name in s.applied && effective(it, s, input) != baseline(it, input) }.map { it.name }.toSet()
        val switchesStoredOff = Knobs.smbSwitches.all { it.read!!(input.profile) == false }
        val smbOn = compiled.changes.any { it.knob in Knobs.smbSwitches && it.value == true }
        return VariantSettings(compiled, s, changed, smbOn && switchesStoredOff)
    }

    /** The value of a knob as this loop's settings have it (for the no-op warning W02). */
    private fun effective(k: Knob, s: LoopSettings, input: LoopInput): Any? = when (k) {
        Knobs.useSmb                                       -> Knobs.smbSwitches.map { it.read!!(s.profile) } + (s.microBolusAllowed ?: input.microBolusAllowed)
        Knobs.activityScaleFactor, Knobs.inactivityScaleFactor -> s.activity.state.ratio
        else                                               -> k.read?.invoke(s.profile)
    }

    private fun baseline(k: Knob, input: LoopInput): Any? = when (k) {
        Knobs.useSmb                                       -> Knobs.smbSwitches.map { it.read!!(input.profile) } + input.microBolusAllowed
        Knobs.activityScaleFactor, Knobs.inactivityScaleFactor -> input.activity.state.ratio
        else                                               -> k.read?.invoke(input.profile)
    }

    /**
     * E12 (DESIGN 4.3, 5.5): the phone's own max_basal / max_iob recomputed from the `phone:` values must equal what
     * the loop stored. With only a patient type, the stored values must at least lie within its hard limits.
     */
    fun phoneMismatches(phone: PhoneSettings, input: LoopInput): List<PhoneMismatch> {
        val pt = phone.patientType ?: return emptyList()
        val p = input.profile
        val out = ArrayList<PhoneMismatch>(0)
        val basalSetting = phone.maxBasalSetting
        if (basalSetting != null) {
            val computed = ConstraintClamp.maxBasal(basalSetting, pt, p.max_daily_basal, p.current_basal, p.max_daily_safety_multiplier, p.current_basal_safety_multiplier)
            if (!ConstraintClamp.sameMaxBasal(p.max_basal, computed)) out += PhoneMismatch("max_basal_setting", p.max_basal, computed)
        } else {
            val limit = HardLimits.MAX_BASAL.getValue(pt.ageType)
            if (p.max_basal > limit + 1e-9) out += PhoneMismatch("patient_type (max_basal)", p.max_basal, limit)
        }
        val iobSetting = phone.maxIobSetting
        if (iobSetting != null) {
            val computed = ConstraintClamp.maxIob(iobSetting, pt)
            if (!ConstraintClamp.sameMaxIob(p.max_iob, computed) && !ConstraintClamp.isLgs(p.max_iob, iobSetting)) out += PhoneMismatch("max_iob_setting", p.max_iob, computed)
        } else {
            val limit = HardLimits.MAX_IOB_SMB.getValue(pt.ageType)
            if (p.max_iob > limit + 1e-9) out += PhoneMismatch("patient_type (max_iob)", p.max_iob, limit)
        }
        return out
    }
}

/**
 * The warnings and E12 that need loops (DESIGN 5.6), collected over the selected loops in timestamp order:
 * W01 (a rule matched nothing), W02 (no-op), W03 (autosens_max in loops with autosens on), W04 (scale clamped),
 * W05 (rules overlap), W06 (SMB switch on where use_smb was off), E12 (phone values do not reproduce the loops).
 */
class VariantChecks(private val file: VariantFile, private val zone: ZoneId) {

    private val ruleMatches = file.variants.map { v -> IntArray(v.rules.size) }
    private val knobApplied = file.variants.map { HashSet<String>() }
    private val knobChanged = file.variants.map { HashSet<String>() }
    private val scaleClamped = LongArray(file.variants.size)
    private val overlaps = LongArray(file.variants.size)
    private val smbWithoutUseSmb = LongArray(file.variants.size)
    private val engineErrors = LongArray(file.variants.size)
    private val approxLoops = LongArray(file.variants.size)
    private val mismatch = LinkedHashMap<String, Pair<Long, Triple<Long, Double, Double>>>()
    var loops = 0L
        private set

    /** One loop's variant results (variant order of the file). */
    fun add(record: LoopRecord) {
        loops++
        record.variants.forEachIndexed { i, v ->
            for (r in v.rules) ruleMatches[i][r - 1]++
            knobApplied[i] += v.appliedKnobs
            knobChanged[i] += v.changedKnobs
            if (v.scaleClamped) scaleClamped[i]++
            if (v.overlap) overlaps[i]++
            if (v.smbSwitchWithoutUseSmb) smbWithoutUseSmb[i]++
            if (v.engineError) engineErrors[i]++
            if (v.inWindow && v.approx) approxLoops[i]++
        }
        for (m in record.phoneMismatches) {
            val prev = mismatch[m.field]
            mismatch[m.field] = if (prev == null) 1L to Triple(record.timestamp, m.stored, m.computed) else (prev.first + 1) to prev.second
        }
    }

    /** E12 errors (empty when the phone values reproduce every loop, or none are given). */
    fun phoneErrors(): List<Diagnostic> = mismatch.map { (field, v) ->
        val (count, first) = v
        val given = when {
            field.startsWith("max_basal_setting") -> "phone.max_basal_setting ${file.phone.maxBasalSetting?.let { VariantFile.num(it) }}"
            field.startsWith("max_iob_setting")   -> "phone.max_iob_setting ${file.phone.maxIobSetting?.let { VariantFile.num(it) }}"
            else                                  -> "phone.patient_type ${file.phone.patientType?.yaml}"
        }
        val what = when {
            field.startsWith("max_iob") || field.endsWith("(max_iob)") -> "max_iob"
            else                                                    -> "max_basal"
        }
        Diagnostic(
            "E12", null,
            String.format(
                Locale.ROOT, "%s does not reproduce the stored %s in %,d loops (first %s, stored %s, %s %s)",
                given, what, count, LOCAL.format(Instant.ofEpochMilli(first.first).atZone(zone)), VariantFile.num(first.second),
                if (field.startsWith("patient_type")) "hard limit" else "computed", VariantFile.num(first.third)
            ),
            "check the value in AAPS > Preferences, or narrow --from/--to to loops after the last change of the setting"
        )
    }

    /** W01, W02, W03, W04, W05, W06 (and engine errors in variant runs, W07), per variant. */
    fun warnings(): Map<String, List<Diagnostic>> = file.variants.withIndex().associate { (i, v) ->
        val w = ArrayList<Diagnostic>()
        if (loops > 0) {
            v.rules.forEachIndexed { r, rule ->
                if (ruleMatches[i][r] == 0) w += Diagnostic("W01", rule.pos, "variant '${v.name}'${if (v.rules.size > 1) " rule ${rule.index}" else ""}: the window (${rule.window.describe()}) matches 0 loops in the selected range")
            }
            for (k in knobApplied[i]) if (k !in knobChanged[i])
                w += Diagnostic("W02", v.pos, "variant '${v.name}': '$k' equals the phone's value in every matching loop (no-op)")
        }
        v.rules.flatMap { it.changes }.filter { it.knob.cls == KnobClass.D }.map { it.knob.name }.distinct().forEach { k ->
            w += Diagnostic("W03", v.pos, "variant '${v.name}': '$k' is approximate (class D, labelled APPROX)")
        }
        if (!v.approx && approxLoops[i] > 0) w += Diagnostic(
            "W03", v.pos, String.format(
                Locale.ROOT, "variant '%s': 'autosens_max' is approximate in %,d loops where autosens was on (labelled APPROX): the stored ratio was limited with the phone's autosens_max",
                v.name, approxLoops[i]
            )
        )
        if (scaleClamped[i] > 0) w += Diagnostic("W04", v.pos, String.format(Locale.ROOT, "variant '%s': a scale result was clamped to the AAPS range in %,d loops", v.name, scaleClamped[i]))
        if (overlaps[i] > 0) w += Diagnostic("W05", v.pos, String.format(Locale.ROOT, "variant '%s': rules overlap on the same knob in %,d loops (the later rule wins)", v.name, overlaps[i]))
        if (smbWithoutUseSmb[i] > 0) w += Diagnostic("W06", v.pos, String.format(Locale.ROOT, "variant '%s': an SMB switch was set to true in %,d loops where the phone had use_smb off", v.name, smbWithoutUseSmb[i]))
        if (engineErrors[i] > 0) w += Diagnostic("W07", v.pos, String.format(Locale.ROOT, "variant '%s': the engine failed in %,d loops (left out of the statistics)", v.name, engineErrors[i]))
        v.name to w
    }

    companion object {

        private val LOCAL: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
    }
}
