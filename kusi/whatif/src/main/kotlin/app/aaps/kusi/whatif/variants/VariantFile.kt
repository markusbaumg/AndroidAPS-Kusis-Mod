package app.aaps.kusi.whatif.variants

import app.aaps.core.data.configuration.Constants
import app.aaps.core.keys.DoubleKey
import app.aaps.kusi.whatif.engine.Op
import app.aaps.kusi.whatif.engine.PatientType
import app.aaps.kusi.whatif.engine.PhoneSettings
import com.charleskorn.kaml.DuplicateKeyException
import com.charleskorn.kaml.Location
import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlException
import com.charleskorn.kaml.YamlList
import com.charleskorn.kaml.YamlMap
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlNull
import com.charleskorn.kaml.YamlPathSegment
import com.charleskorn.kaml.YamlScalar
import java.time.DayOfWeek
import java.util.Locale

/**
 * One change of a rule as written in the file. [value] is a Boolean for switches; for numbers the absolute
 * value (BG knobs in mg/dL) with [Op.SET], or the factor with [Op.SCALE].
 */
data class RuleChange(val knob: Knob, val op: Op, val value: Any, val text: String, val pos: Pos) {

    /** e.g. "autoISF_max x0.8", "dura_ISF_weight = 0", "target_low = 99 mg/dL (5.5 mmol/L)". */
    fun describe(): String = when (op) {
        Op.SCALE -> "${knob.name} x${VariantFile.num(value as Double)}"
        Op.SET   -> when (value) {
            is Boolean -> "${knob.name} = $value"
            else       -> {
                val v = VariantFile.num(value as Double)
                if (knob.type == KnobType.BG && text.contains("mmol", ignoreCase = true)) "${knob.name} = $v mg/dL ($text)" else "${knob.name} = $v"
            }
        }
    }
}

/** A rule: a window and the changes that apply inside it. [index] is 1-based, as in the CSV column `rules`. */
data class Rule(val index: Int, val window: Window, val changes: List<RuleChange>, val pos: Pos)

/** A named variant: a list of rules applied in order (a later rule overrides the same knob). */
data class Variant(val name: String, val note: String?, val rules: List<Rule>, val pos: Pos) {

    /** Uses a class D knob. Such a variant is APPROX in the loops where the knob meets a stored input (LoopSettings.approxReasons). */
    val usesClassD: Boolean get() = rules.any { r -> r.changes.any { it.knob.cls == KnobClass.D } }

    /** The change as text, e.g. "autoISF_max x0.8 (always)" or "rule 1: ... (time 06:00-10:00); rule 2: ...". */
    fun describe(): String =
        if (rules.size == 1) rules[0].let { r -> r.changes.joinToString(", ") { it.describe() } + " (" + r.window.describe() + ")" }
        else rules.joinToString("; ") { r -> "rule ${r.index}: " + r.changes.joinToString(", ") { it.describe() } + " (" + r.window.describe() + ")" }
}

/**
 * A parsed variants file (DESIGN 5.1): `version: 1`, an optional `phone:` block and the variants in file
 * order. Static warnings (W03) are in [warnings]; the warnings that need loops come from [VariantCompiler].
 */
data class VariantFile(val fileName: String, val phone: PhoneSettings, val variants: List<Variant>, val warnings: List<Diagnostic>) {

    companion object {

        const val VERSION = 1
        val NAME = Regex("[a-z0-9][a-z0-9._-]{0,39}")
        const val RESERVED = "control"
        const val MAX_SCALE = 100.0

        fun num(v: Double): String = if (v == Math.rint(v) && kotlin.math.abs(v) < 1e15) v.toLong().toString() else String.format(Locale.ROOT, "%s", v)

        /** Parses and checks a variants file; throws [VariantFileException] with every error found. */
        fun parse(text: String, fileName: String): VariantFile = VariantParser(fileName).parse(text)
    }
}

/** The strict reader (DESIGN 5.1, 5.6): walks the YAML node tree, so every error has its line and column. */
private class VariantParser(private val fileName: String) {

    private val diags = ArrayList<Diagnostic>()

    private fun err(code: String, node: YamlNode?, message: String, fix: String? = null) {
        diags += Diagnostic(code, node?.let { pos(it) }, message, fix)
    }

    private fun pos(n: YamlNode): Pos = loc(n.path.endLocation)
    private fun loc(l: Location) = Pos(l.line, l.column)

    fun parse(text: String): VariantFile {
        val root = try {
            Yaml.default.parseToYamlNode(text)
        } catch (e: DuplicateKeyException) {
            val keys = e.duplicatePath.segments.filterIsInstance<YamlPathSegment.MapElementKey>().map { it.key }
            val code = if (keys.size == 2 && keys[0] == "variants") "E09" else "E05"
            val what = if (code == "E09") "variant name '${e.key}' is used twice" else "'${e.key}' is given twice (first at line ${e.originalLocation.line})"
            throw VariantFileException(fileName, listOf(Diagnostic(code, loc(e.duplicateLocation), what, "keep one; a variant name and a knob of a rule must be unique")))
        } catch (e: YamlException) {
            throw VariantFileException(fileName, listOf(Diagnostic("E00", Pos(e.line, e.column), "not valid YAML: ${e.message.lineSequence().firstOrNull() ?: "syntax error"}")))
        }
        if (root !is YamlMap) {
            err("E00", root, "the file must be a map with 'version', 'phone' and 'variants'", "start from sample-variants.yaml (README)")
            throw VariantFileException(fileName, diags)
        }
        unknownKeys(root, TOP_KEYS, "top-level key")
        // version
        val version = root.entries.entries.firstOrNull { it.key.content == "version" }
        when {
            version == null -> err("E13", root, "'version' is missing", "put 'version: 1' at the top")
            (version.value as? YamlScalar)?.content?.trim() != "$VERSION_TEXT" ->
                err("E13", version.value, "version: ${(version.value as? YamlScalar)?.content ?: "?"} is not supported (this build reads version ${VariantFile.VERSION})")
        }
        val phone = root.child("phone")?.let { parsePhone(it) } ?: PhoneSettings()
        val variantsNode = root.child("variants")
        val variants = ArrayList<Variant>()
        when (variantsNode) {
            null       -> err("E10", root, "no 'variants:' section", "add at least one variant, see sample-variants.yaml")
            is YamlMap -> {
                if (variantsNode.entries.isEmpty()) err("E10", variantsNode, "'variants:' is empty", "add at least one variant")
                for ((k, v) in variantsNode.entries) parseVariant(k, v, phone)?.let { variants += it }
            }

            else       -> err("E03", variantsNode, "'variants' must be a map of variant name -> settings")
        }
        // static warnings (the loop checks count the loops that really are approximate, per reason)
        val warnings = ArrayList<Diagnostic>()
        for (v in variants) for (r in v.rules) for (c in r.changes) if (c.knob.cls == KnobClass.D)
            warnings += Diagnostic(
                "W03", c.pos, "variant '${v.name}': '${c.knob.name}' can be approximate (class D; each loop where it is gets the label APPROX): " +
                    c.knob.note.removePrefix("APPROX: ")
            )
        if (diags.any { it.isError }) throw VariantFileException(fileName, diags + warnings)
        return VariantFile(fileName, phone, variants, diags + warnings)
    }

    private fun YamlMap.child(name: String): YamlNode? = entries.entries.firstOrNull { it.key.content == name }?.value

    private fun unknownKeys(map: YamlMap, allowed: List<String>, what: String) {
        for (k in map.entries.keys) if (k.content !in allowed)
            err("E01", k, "unknown $what '${k.content}'", suggest(k.content, allowed)?.let { "did you mean '$it'?" } ?: "allowed: ${allowed.joinToString()}")
    }

    // ---- phone: ----
    private fun parsePhone(node: YamlNode): PhoneSettings {
        if (node !is YamlMap) {
            err("E03", node, "'phone' must be a map (patient_type, max_basal_setting, max_iob_setting, temp_basal_step)")
            return PhoneSettings()
        }
        unknownKeys(node, PHONE_KEYS, "phone field")
        val pt = node.child("patient_type")?.let { n ->
            val text = (n as? YamlScalar)?.content
            PatientType.parse(text ?: "").also {
                if (it == null) err("E03", n, "phone.patient_type '${text ?: "?"}' is not a patient type", "use one of ${PatientType.entries.joinToString { p -> p.yaml }} (AAPS > Preferences > General)")
            }
        }
        val maxBasal = node.child("max_basal_setting")?.let { number(it, "phone.max_basal_setting", DoubleKey.ApsMaxBasal.min, DoubleKey.ApsMaxBasal.max, "AAPS limit of openapsma_max_basal") }
        val maxIob = node.child("max_iob_setting")?.let { number(it, "phone.max_iob_setting", DoubleKey.ApsSmbMaxIob.min, DoubleKey.ApsSmbMaxIob.max, "AAPS limit of openapsmb_max_iob") }
        val step = node.child("temp_basal_step")?.let { number(it, "phone.temp_basal_step", TEMP_BASAL_STEP_MIN, TEMP_BASAL_STEP_MAX, "temp basal steps of the AAPS pumps; Omnipod DASH 0.05") }
        return PhoneSettings(pt, maxBasal, maxIob, step)
    }

    private fun number(n: YamlNode, what: String, min: Double, max: Double, limit: String): Double? {
        val text = (n as? YamlScalar)?.content
        val v = text?.trim()?.toDoubleOrNull()?.takeIf { it.isFinite() }
        if (v == null) {
            err("E03", n, "'$what: ${text ?: describe(n)}' - a number is expected")
            return null
        }
        if (v < min || v > max) {
            err("E04", n, "'$what: ${text.trim()}' is outside ${VariantFile.num(min)}..${VariantFile.num(max)} ($limit)")
            return null
        }
        return v
    }

    // ---- variants ----
    private fun parseVariant(key: YamlScalar, node: YamlNode, phone: PhoneSettings): Variant? {
        val name = key.content
        val nameOk = when {
            name == VariantFile.RESERVED     -> {
                err("E09", key, "variant name 'control' is reserved (the control replay)", "choose another name")
                false
            }

            !VariantFile.NAME.matches(name) -> {
                err("E09", key, "variant name '$name' must match [a-z0-9][a-z0-9._-]{0,39}", "use lower case letters, digits, '.', '_' or '-', for example '${slug(name)}'")
                false
            }

            else                            -> true
        }
        if (node !is YamlMap) {
            err("E03", node, "variant '$name' must be a map (note, set, scale, when or rules)")
            return null
        }
        unknownKeys(node, VARIANT_KEYS, "key in variant '$name'")
        val note = node.child("note")?.let { n ->
            (n as? YamlScalar)?.content ?: null.also { err("E03", n, "note of '$name' must be text") }
        }
        val rulesNode = node.child("rules")
        val shorthand = listOf("set", "scale", "when").mapNotNull { k -> node.entries.keys.firstOrNull { it.content == k } }
        val rules = ArrayList<Rule>()
        if (rulesNode != null) {
            shorthand.forEach { err("E03", it, "'${it.content}' next to 'rules' in variant '$name'", "move it into one of the rules") }
            when (rulesNode) {
                is YamlList -> {
                    if (rulesNode.items.isEmpty()) err("E10", rulesNode, "variant '$name' changes nothing (rules is empty)")
                    rulesNode.items.forEachIndexed { i, r ->
                        if (r !is YamlMap) err("E03", r, "rule ${i + 1} of '$name' must be a map (when, set, scale)")
                        else {
                            unknownKeys(r, RULE_KEYS, "key in rule ${i + 1} of '$name'")
                            parseRule(i + 1, r, name, "variant '$name' rule ${i + 1}", phone)?.let { rules += it }
                        }
                    }
                }

                else        -> err("E03", rulesNode, "'rules' of '$name' must be a list of rules (- when: ... set: ...)")
            }
        } else parseRule(1, node, name, "variant '$name'", phone)?.let { rules += it }
        return if (nameOk && rules.isNotEmpty()) Variant(name, note, rules, pos(key)) else null
    }

    private fun parseRule(index: Int, map: YamlMap, variant: String, label: String, phone: PhoneSettings): Rule? {
        val setNode = map.child("set")
        val scaleNode = map.child("scale")
        if (setNode == null && scaleNode == null) {
            err("E10", map, "$label changes nothing (no set or scale)", "add set: { knob: value } or scale: { knob: factor }")
            return null
        }
        val changes = ArrayList<RuleChange>()
        val setKnobs = HashMap<Knob, YamlScalar>()
        setNode?.let { n -> changesOf(n, Op.SET, variant, phone)?.forEach { (k, c) -> setKnobs[c.knob] = k; changes += c } }
        scaleNode?.let { n ->
            changesOf(n, Op.SCALE, variant, phone)?.forEach { (k, c) ->
                if (c.knob in setKnobs) err("E05", k, "'${c.knob.name}' is in both set and scale of the same rule", "keep one of them")
                else changes += c
            }
        }
        val window = map.child("when")?.let { parseWindow(it, variant) } ?: Window.ALWAYS
        return if (changes.isEmpty()) null else Rule(index, window, changes, pos(map))
    }

    private fun changesOf(node: YamlNode, op: Op, variant: String, phone: PhoneSettings): List<Pair<YamlScalar, RuleChange>>? {
        val word = if (op == Op.SET) "set" else "scale"
        if (node !is YamlMap) {
            err("E03", node, "'$word' of '$variant' must be a map of knob -> ${if (op == Op.SET) "value" else "factor"}", "for example $word: { autoISF_max: ${if (op == Op.SET) "1.5" else "0.8"} }")
            return null
        }
        if (node.entries.isEmpty()) err("E10", node, "variant '$variant' changes nothing ('$word' is empty)")
        val out = ArrayList<Pair<YamlScalar, RuleChange>>()
        for ((k, v) in node.entries) {
            val knob = knob(k) ?: continue
            if (op == Op.SCALE && (knob.type == KnobType.BOOLEAN)) {
                err("E06", k, "scale is only for numbers; '${knob.name}' is a switch", "use set: { ${knob.name}: true|false }")
                continue
            }
            if (op == Op.SCALE && knob.read == null) {
                err("E06", k, "scale needs the value stored in each loop, and '${knob.name}' is not stored there", "use set: { ${knob.name}: <value> }")
                continue
            }
            // the loops store max_iob and max_basal after the constraint chain, so a factor on them would scale a clamped
            // value; scale multiplies the phone's setting instead, which only the phone: block holds
            val scaleSetting = when (knob) {
                Knobs.maxIob   -> PhoneField.MAX_IOB_SETTING
                Knobs.maxBasal -> PhoneField.MAX_BASAL_SETTING
                else           -> null
            }
            if (op == Op.SCALE && scaleSetting != null && (if (scaleSetting == PhoneField.MAX_IOB_SETTING) phone.maxIobSetting else phone.maxBasalSetting) == null) {
                err(
                    "E06", k, "scale on '${knob.name}' multiplies phone.${scaleSetting.yaml}, which is missing: the loops store only the clamped ${knob.name}",
                    "add phone.${scaleSetting.yaml} (AAPS > Preferences), or use set: { ${knob.name}: <value> }"
                )
                continue
            }
            val missing = knob.needs.filter { f ->
                when (f) {
                    PhoneField.PATIENT_TYPE      -> phone.patientType == null
                    PhoneField.MAX_BASAL_SETTING -> phone.maxBasalSetting == null
                    PhoneField.MAX_IOB_SETTING   -> phone.maxIobSetting == null
                }
            }
            if (missing.isNotEmpty())
                err("E11", k, "'${knob.name}' needs ${knob.needs.joinToString(" and ") { "phone.${it.yaml}" }}: ${needsWhy(knob)}", "add ${missing.joinToString { "phone.${it.yaml}" }} (values from AAPS > Preferences)")
            val value = if (op == Op.SET) setValue(knob, v) else scaleValue(knob, v)
            if (value != null) out += k to RuleChange(knob, op, value, (v as? YamlScalar)?.content?.trim() ?: "", pos(v))
        }
        return out
    }

    private fun needsWhy(k: Knob): String =
        if (PhoneField.MAX_BASAL_SETTING in k.needs) "the loops store only the clamped max_basal"
        else "the loops store the value after the hard limit of the patient type"

    private fun knob(k: YamlScalar): Knob? {
        val name = k.content
        Knobs.find(name)?.let { return it }
        Knobs.unsupported[name]?.let { why ->
            err("E02", k, "unsupported in v1: '$name' - $why")
            return null
        }
        Knobs.all.firstOrNull { it.keyName == name }?.let { kn ->
            err("E01", k, "unknown knob '$name' - this is the AAPS key of '${kn.name}'", "use the knob name '${kn.name}' (whatif knobs lists all)")
            return null
        }
        val candidates = Knobs.all.map { it.name } + Knobs.unsupported.keys
        err("E01", k, "unknown knob '$name'", (suggest(name, candidates)?.let { "did you mean '$it'? " } ?: "") + "(whatif knobs lists all)")
        return null
    }

    private fun setValue(knob: Knob, n: YamlNode): Any? {
        val text = (n as? YamlScalar)?.content?.trim()
        if (text == null) {
            err("E03", n, "'${knob.name}: ${describe(n)}' - ${expected(knob)} is expected")
            return null
        }
        if (knob.type == KnobType.BOOLEAN) {
            val b = when (text) {
                "true"  -> true
                "false" -> false
                else    -> {
                    err("E03", n, "'${knob.name}: $text' - true or false is expected")
                    return null
                }
            }
            if (knob == Knobs.useSmb && b) {
                err("E02", n, "unsupported in v1: 'use_smb: true' - the stored SMB switches already include use_smb", "set the single switches (enableSMB_always, ...) instead")
                return null
            }
            return b
        }
        val mgdl: Double = if (knob.type == KnobType.BG) bg(knob, text, n) ?: return null
        else {
            val v = text.toDoubleOrNull()?.takeIf { it.isFinite() }
            if (v == null) {
                err("E03", n, "'${knob.name}: $text' - ${expected(knob)} is expected")
                return null
            }
            if (knob.type == KnobType.INT && v != Math.rint(v)) {
                err("E03", n, "'${knob.name}: $text' - a whole number is expected")
                return null
            }
            v
        }
        val lo = knob.min
        val hi = knob.max
        if (lo != null && hi != null && (mgdl < lo - 1e-9 || mgdl > hi + 1e-9)) {
            val unit = if (knob.type == KnobType.BG) " mg/dL" else ""
            err("E04", n, "'${knob.name}: $text' is outside ${VariantFile.num(lo)}..${VariantFile.num(hi)}$unit (AAPS limit of ${knob.name})")
            return null
        }
        return mgdl
    }

    /** A plain number (mg/dL), or "<n> mmol/L" / "<n> mg/dL" (DESIGN 5.2; mmol/L x Constants.MMOLL_TO_MGDL as AAPS). */
    private fun bg(knob: Knob, text: String, n: YamlNode): Double? {
        val m = BG_TEXT.matchEntire(text)
        val v = m?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it.isFinite() }
        if (m == null || v == null) {
            err("E03", n, "'${knob.name}: $text' - a number (mg/dL) or \"<n> mmol/L\" is expected")
            return null
        }
        return when (m.groupValues[2].trim().lowercase()) {
            "", "mg/dl" -> v
            "mmol/l"    -> v * Constants.MMOLL_TO_MGDL
            else        -> {
                err("E14", n, "'$text' - unit must be \"mmol/L\" or \"mg/dL\"")
                null
            }
        }
    }

    private fun scaleValue(knob: Knob, n: YamlNode): Double? {
        val text = (n as? YamlScalar)?.content?.trim()
        val v = text?.toDoubleOrNull()?.takeIf { it.isFinite() }
        if (v == null) {
            err("E03", n, "'scale ${knob.name}: ${text ?: describe(n)}' - a plain factor is expected, for example 0.8")
            return null
        }
        if (v <= 0.0 || v > VariantFile.MAX_SCALE) {
            err("E04", n, "'scale ${knob.name}: $text' is outside the factor range (above 0, at most ${VariantFile.num(VariantFile.MAX_SCALE)})")
            return null
        }
        return v
    }

    private fun expected(k: Knob) = when (k.type) {
        KnobType.BOOLEAN -> "true or false"
        KnobType.INT     -> "a whole number"
        KnobType.DOUBLE  -> "a number"
        KnobType.BG      -> "a number (mg/dL) or \"<n> mmol/L\""
    }

    // ---- when: ----
    private fun parseWindow(node: YamlNode, variant: String): Window? {
        if (node !is YamlMap) {
            err("E03", node, "'when' of '$variant' must be a map (time, days, dates, tt)")
            return null
        }
        unknownKeys(node, WHEN_KEYS, "condition in 'when' of '$variant'")
        val time = node.child("time")?.let { n ->
            val text = (n as? YamlScalar)?.content
            TimeWindow.parse(text ?: "") ?: null.also {
                err("E07", n, "time '${text ?: describe(n)}': use \"HH:MM-HH:MM\", for example \"22:00-06:00\"", "start and end must differ; leave time out for the whole day")
            }
        }
        val days = node.child("days")?.let { n ->
            val items = (n as? YamlList)?.items
            if (items == null || items.isEmpty()) {
                err("E03", n, "days of '$variant' must be a list, for example [sat, sun] or [mon..fri]")
                null
            } else {
                val out = LinkedHashSet<DayOfWeek>()
                for (item in items) {
                    val d = (item as? YamlScalar)?.content?.let { DayNames.parse(it) }
                    if (d == null) err("E03", item, "'${(item as? YamlScalar)?.content ?: describe(item)}' is not a day", "use mon, tue, wed, thu, fri, sat, sun or a range like mon..fri")
                    else out += d
                }
                out.takeIf { it.isNotEmpty() }
            }
        }
        val dates = node.child("dates")?.let { n ->
            val text = (n as? YamlScalar)?.content
            Window.parseDates(text ?: "").getOrElse { e ->
                err("E08", n, "dates '${text ?: describe(n)}': ${e.message}")
                null
            }
        }
        val tt = node.child("tt")?.let { n ->
            when ((n as? YamlScalar)?.content?.trim()) {
                "true"  -> true
                "false" -> false
                else    -> null.also { err("E03", n, "tt of '$variant' must be true (only loops with a temp target) or false (only without)") }
            }
        }
        return Window(time, days, dates, tt)
    }

    private fun describe(n: YamlNode): String = when (n) {
        is YamlNull -> "(empty)"
        is YamlMap  -> "a map"
        is YamlList -> "a list"
        else        -> "?"
    }

    private fun slug(s: String) = s.lowercase().replace(Regex("[^a-z0-9._-]+"), "-").trim('-', '.', '_').take(40).ifEmpty { "variant-1" }

    companion object {

        const val VERSION_TEXT = "1"
        val TOP_KEYS = listOf("version", "phone", "variants")
        val PHONE_KEYS = listOf("patient_type", "max_basal_setting", "max_iob_setting", "temp_basal_step")
        const val TEMP_BASAL_STEP_MIN = 0.01
        const val TEMP_BASAL_STEP_MAX = 0.1
        val VARIANT_KEYS = listOf("note", "set", "scale", "when", "rules")
        val RULE_KEYS = listOf("when", "set", "scale")
        val WHEN_KEYS = listOf("time", "days", "dates", "tt")
        val BG_TEXT = Regex("""^(-?\d+(?:\.\d+)?)\s*(\S.*)?$""")

        /** The closest candidate by edit distance (case-insensitive), if it is close enough to be a typo. */
        fun suggest(name: String, candidates: Collection<String>): String? {
            val lower = name.lowercase()
            candidates.firstOrNull { it.lowercase() == lower }?.let { return it }
            val best = candidates.minByOrNull { distance(lower, it.lowercase()) } ?: return null
            return best.takeIf { distance(lower, it.lowercase()) <= maxOf(2, name.length / 4) }
        }

        private fun distance(a: String, b: String): Int {
            var prev = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                val cur = IntArray(b.length + 1)
                cur[0] = i
                for (j in 1..b.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = cur
            }
            return prev[b.length]
        }
    }
}
