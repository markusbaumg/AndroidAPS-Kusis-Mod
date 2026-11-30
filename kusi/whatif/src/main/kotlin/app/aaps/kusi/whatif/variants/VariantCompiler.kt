package app.aaps.kusi.whatif.variants

import app.aaps.core.interfaces.utils.HardLimits
import app.aaps.kusi.whatif.engine.ConstraintClamp
import app.aaps.kusi.whatif.engine.KnobChange
import app.aaps.kusi.whatif.engine.LoopRefused
import app.aaps.kusi.whatif.engine.LoopSettings
import app.aaps.kusi.whatif.engine.PhoneSettings
import app.aaps.kusi.whatif.engine.Settings
import app.aaps.kusi.whatif.engine.StepRounding
import app.aaps.kusi.whatif.input.EraKind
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

/**
 * What a variant does to one loop, before the engine runs (shared by `run`, `check` and `show`). [error] is set when the
 * settings could not be built for this loop (e.g. a scaled isf the phone would refuse, LoopRefused): the variant has no
 * result there (W07).
 */
class VariantSettings(
    val compiled: CompiledLoop,
    val settings: LoopSettings?,
    val changedKnobs: Set<String>,
    val unverifiedSwitches: List<String>,
    val error: String? = null
) {

    /** In the window: a rule matched and at least one of its knobs applies to this loop (DESIGN 5.2), or it failed there. */
    val inWindow: Boolean get() = error != null || (settings != null && settings.applied.isNotEmpty())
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

    /**
     * Compiles [variant] for [input] and builds its settings; null settings when no rule matches. A failure while building
     * them (review F10) is caught here, so one loop can never abort a run: it becomes [VariantSettings.error].
     */
    fun settings(variant: Variant, input: LoopInput, zone: ZoneId, phone: PhoneSettings): VariantSettings {
        val compiled = compile(variant, input, zone)
        if (!compiled.matched) return VariantSettings(compiled, null, emptySet(), emptyList())
        val s = try {
            Settings.build(input, compiled.changes, phone)
        } catch (e: Exception) {
            return VariantSettings(compiled, null, emptySet(), emptyList(), errorText(e))
        }
        val changed = compiled.changes.map { it.knob }.filter { it.name in s.applied && effective(it, s, input) != baseline(it, input) }.map { it.name }.toSet()
        return VariantSettings(compiled, s, changed, unverifiedSwitches(compiled.changes, input))
    }

    /** One line for W07: the refusal as it is, anything else with its class. */
    fun errorText(e: Throwable): String {
        val msg = e.message?.lineSequence()?.firstOrNull()?.take(200) ?: ""
        return if (e is LoopRefused) msg else "${e::class.simpleName}: $msg"
    }

    /**
     * W06 (review F8): SMB switches the variant sets to true where the loop stored them false, and the row does not show that
     * the phone would have let them on. The phone stores each switch AND-ed with use_smb, and enableSMB_always and
     * enableSMB_after_carbs also with advanced filtering (SafetyPlugin: the BG source must support it). The row shows
     * - use_smb on when microBolusAllowed was true (isSMBModeEnabled is false with use_smb off) or any switch was on;
     * - advanced filtering on when enableSMB_always or enableSMB_after_carbs was on.
     * enableUAM needs no such check: its constraint chain is the preference alone (Knobs.enableUam).
     */
    fun unverifiedSwitches(changes: List<KnobChange>, input: LoopInput): List<String> {
        val stored = input.profile
        val useSmbShown = input.microBolusAllowed || Knobs.smbSwitches.any { it.read!!(stored) == true }
        val filteringShown = Knobs.filteredSmbSwitches.any { it.read!!(stored) == true }
        if (changes.any { it.knob == Knobs.useSmb }) return emptyList()   // use_smb: false wins over every switch
        return changes.filter { it.knob in Knobs.smbSwitches && it.value == true && it.knob.read!!(stored) == false }.mapNotNull { c ->
            when {
                !useSmbShown                                               -> "${c.knob.name} where use_smb may have been off"
                c.knob in Knobs.filteredSmbSwitches && !filteringShown     -> "${c.knob.name} where advanced filtering may have been off"
                else                                                       -> null
            }
        }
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
     * the loop stored. With only a patient type, the stored values must at least lie within its hard limits. The step
     * rounding follows the row's build: 3.4 rounded max_basal to the nearest pump step, 4.0 floors it.
     */
    fun phoneMismatches(phone: PhoneSettings, input: LoopInput): List<PhoneMismatch> {
        val pt = phone.patientType ?: return emptyList()
        val p = input.profile
        val out = ArrayList<PhoneMismatch>(0)
        val basalSetting = phone.maxBasalSetting
        if (basalSetting != null) {
            val rounding = if (input.build.kind == EraKind.CROSS_VERSION) StepRounding.NEAREST else StepRounding.FLOOR
            val computed = ConstraintClamp.maxBasal(
                basalSetting, pt, p.max_daily_basal, p.current_basal, p.max_daily_safety_multiplier, p.current_basal_safety_multiplier, phone.tempBasalStep, rounding
            )
            if (!ConstraintClamp.sameMaxBasal(p.max_basal, computed, phone.tempBasalStep != null, rounding)) out += PhoneMismatch("max_basal_setting", p.max_basal, computed)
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
 * W01 (a rule matched nothing), W02 (no-op), W03 (approximate loops, per reason), W04 (scale clamped), W05 (rules
 * overlap), W06 (SMB switch on where the row does not show the phone would allow it), W07 (the variant could not run),
 * E12 (phone values do not reproduce the loops).
 */
class VariantChecks(private val file: VariantFile, private val zone: ZoneId) {

    private val ruleMatches = file.variants.map { v -> IntArray(v.rules.size) }
    private val knobApplied = file.variants.map { HashSet<String>() }
    private val knobChanged = file.variants.map { HashSet<String>() }
    private val scaleClamped = LongArray(file.variants.size)
    private val overlaps = LongArray(file.variants.size)
    private val switches = file.variants.map { LinkedHashMap<String, Long>() }
    private val engineErrors = LongArray(file.variants.size)
    private val firstError = arrayOfNulls<String>(file.variants.size)
    private val approxLoops = LongArray(file.variants.size)
    private val approxReasons = file.variants.map { LinkedHashMap<String, Long>() }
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
            for (s in v.unverifiedSwitches) switches[i][s] = (switches[i][s] ?: 0L) + 1
            if (v.engineError) {
                engineErrors[i]++
                if (firstError[i] == null) firstError[i] = v.error
            }
            if (v.inWindow && v.approx) {
                approxLoops[i]++
                for (a in v.approxReasons) approxReasons[i][a] = (approxReasons[i][a] ?: 0L) + 1
            }
        }
        for (m in record.phoneMismatches) {
            val prev = mismatch[m.field]
            mismatch[m.field] = if (prev == null) 1L to Triple(record.timestamp, m.stored, m.computed) else (prev.first + 1) to prev.second
        }
    }

    /** Loops in the window of variant [i] whose what-if is approximate, per reason (report banner). */
    fun approxReasons(i: Int): Map<String, Long> = approxReasons[i]

    /** E12 errors (empty when the phone values reproduce every loop, or none are given). */
    fun phoneErrors(): List<Diagnostic> = mismatch.map { (field, v) ->
        val (count, first) = v
        val given = when {
            field.startsWith("max_basal_setting") -> "phone.max_basal_setting ${file.phone.maxBasalSetting?.let { VariantFile.num(it) }}" +
                (file.phone.tempBasalStep?.let { " (temp_basal_step ${VariantFile.num(it)})" } ?: "")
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

    /** W01, W02, W03, W04, W05, W06 and W07, per variant. */
    fun warnings(): Map<String, List<Diagnostic>> = file.variants.withIndex().associate { (i, v) ->
        val w = ArrayList<Diagnostic>()
        fun n(x: Long) = String.format(Locale.ROOT, "%,d", x)
        if (loops > 0) {
            v.rules.forEachIndexed { r, rule ->
                if (ruleMatches[i][r] == 0) w += Diagnostic("W01", rule.pos, "variant '${v.name}'${if (v.rules.size > 1) " rule ${rule.index}" else ""}: the window (${rule.window.describe()}) matches 0 loops in the selected range")
            }
            for (k in knobApplied[i]) if (k !in knobChanged[i])
                w += Diagnostic("W02", v.pos, "variant '${v.name}': '$k' equals the phone's value in every matching loop (no-op)")
        }
        if (approxLoops[i] > 0) w += Diagnostic(
            "W03", v.pos, "variant '${v.name}': approximate in ${n(approxLoops[i])} loops (labelled APPROX): " +
                approxReasons[i].entries.joinToString("; ") { "${it.key} in ${n(it.value)}" }
        )
        if (scaleClamped[i] > 0) w += Diagnostic("W04", v.pos, String.format(Locale.ROOT, "variant '%s': a scale result was clamped to the AAPS range in %,d loops", v.name, scaleClamped[i]))
        if (overlaps[i] > 0) w += Diagnostic("W05", v.pos, String.format(Locale.ROOT, "variant '%s': rules overlap on the same knob in %,d loops (the later rule wins)", v.name, overlaps[i]))
        if (switches[i].isNotEmpty()) w += Diagnostic(
            "W06", v.pos, "variant '${v.name}': an SMB switch was set to true where the phone may not have allowed it: " +
                switches[i].entries.joinToString("; ") { "${it.key} (${n(it.value)} loops)" },
            "the phone AND-s every SMB switch with use_smb, and enableSMB_always / enableSMB_after_carbs also with advanced filtering (the BG source)"
        )
        if (engineErrors[i] > 0) w += Diagnostic(
            "W07", v.pos, "variant '${v.name}': no result in ${n(engineErrors[i])} loops (left out of the statistics)" + (firstError[i]?.let { "; first: $it" } ?: "")
        )
        v.name to w
    }

    companion object {

        private val LOCAL: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
    }
}
