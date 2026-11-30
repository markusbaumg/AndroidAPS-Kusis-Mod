package app.aaps.kusi.whatif

import app.aaps.core.data.configuration.Constants
import app.aaps.kusi.whatif.cli.Commands
import app.aaps.kusi.whatif.engine.Op
import app.aaps.kusi.whatif.engine.PatientType
import app.aaps.kusi.whatif.input.ListSource
import app.aaps.kusi.whatif.input.SourceItem
import app.aaps.kusi.whatif.input.TimeRange
import app.aaps.kusi.whatif.pipeline.Pipeline
import app.aaps.kusi.whatif.variants.Diagnostic
import app.aaps.kusi.whatif.variants.Pos
import app.aaps.kusi.whatif.variants.VariantFile
import app.aaps.kusi.whatif.variants.VariantFileException
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The strict variants file (DESIGN 5.1, 5.6): every error code E00-E14 with its place, and the loop warnings. */
class VariantFileTest {

    private val zone = ZoneId.of("Europe/Zurich")

    private fun diags(yaml: String): List<Diagnostic> = try {
        VariantFile.parse(yaml.trimIndent(), "v.yaml").warnings
    } catch (e: VariantFileException) {
        e.diagnostics
    }

    private fun errors(yaml: String) = diags(yaml).filter { it.isError }
    private fun codes(yaml: String) = errors(yaml).map { it.code }.toSet()

    /** A file with one variant `a` whose body is [body] (YAML lines, indented by 4). */
    private fun one(body: String) = "version: 1\nvariants:\n  a:\n" + body.trimIndent().lines().joinToString("\n") { "    $it" }

    private fun assertCode(code: String, yaml: String) {
        val c = codes(yaml)
        assertTrue(code in c, "expected $code, got $c for:\n$yaml")
    }

    @Test
    fun sampleVariantsParseWithoutWarnings() {
        val f = VariantFile.parse(Commands.sampleVariants(), "sample-variants.yaml")
        assertEquals(8, f.variants.size)
        assertTrue(f.warnings.isEmpty(), f.warnings.toString())
        assertEquals(null, f.phone.patientType)
        assertEquals("autoISF_max x0.8 (time 22:00-06:00)", f.variants.last().describe())
        assertTrue(f.variants.none { it.approx })
    }

    @Test
    fun e00NotYaml() {
        assertCode("E00", "variants: [")
        assertCode("E00", "- a\n- b")
        assertCode("E00", "just text")
    }

    @Test
    fun e01UnknownKnobOrKeyWithSuggestion() {
        val e = errors(one("set: { autoIsf_max: 1.5 }")).single()
        assertEquals("E01", e.code)
        assertEquals(Pos(4, 12), e.pos)
        assertTrue(e.fix!!.contains("autoISF_max"), e.fix)
        assertEquals("E01 v.yaml:4:12 unknown knob 'autoIsf_max' - did you mean 'autoISF_max'? (whatif knobs lists all)", e.format("v.yaml"))
        // the AAPS preference key instead of the knob name
        assertTrue(errors(one("set: { openapsmb_max_iob: 5 }")).single().message.contains("AAPS key"))
        assertCode("E01", "version: 1\nvariant:\n  a:\n    set: { autoISF_max: 1.5 }")
        assertCode("E01", one("set: { autoISF_max: 1.5 }\nwhen: { hours: \"06:00-10:00\" }"))
        assertCode("E01", "version: 1\nphone: { patienttype: adult }\nvariants:\n  a:\n    set: { autoISF_max: 1.5 }")
    }

    @Test
    fun e02Unsupported() {
        assertCode("E02", one("set: { basal: 1.0 }"))
        assertCode("E02", one("set: { autoisf_parabola_smoothed: true }"))
        assertCode("E02", one("set: { use_smb: true }"))
        assertCode("E02", one("set: { target_bg: 100 }"))
    }

    @Test
    fun e03WrongKind() {
        assertCode("E03", one("set: { autoISF_max: high }"))
        assertCode("E03", one("set: { enable_autoISF: maybe }"))
        assertCode("E03", one("set: { iob_threshold_percent: 50.5 }"))
        assertCode("E03", one("set: [ autoISF_max ]"))
        assertCode("E03", one("set: { autoISF_max: 1.5 }\nwhen: { days: sat }"))
        assertCode("E03", one("set: { autoISF_max: 1.5 }\nwhen: { tt: sometimes }"))
        assertCode("E03", "version: 1\nphone: { patient_type: grownup }\nvariants:\n  a:\n    set: { autoISF_max: 1.5 }")
    }

    @Test
    fun e04OutOfRange() {
        assertCode("E04", one("set: { autoISF_max: 5 }"))
        assertCode("E04", one("scale: { autoISF_max: 0 }"))
        assertCode("E04", one("scale: { autoISF_max: 101 }"))
        assertCode("E04", one("set: { target_low: \"2 mmol/L\" }"))
    }

    @Test
    fun e05SameKnobTwice() {
        assertCode("E05", one("set: { autoISF_max: 1.5 }\nscale: { autoISF_max: 0.8 }"))
        assertCode("E05", one("set: { autoISF_max: 1.5, autoISF_max: 1.2 }"))
    }

    @Test
    fun e06ScaleOnSwitchOrUnstoredKnob() {
        assertCode("E06", one("scale: { enable_autoISF: 2 }"))
        assertCode("E06", one("scale: { activity_scale_factor: 2 }"))
    }

    @Test
    fun e07TimeWindow() {
        assertCode("E07", one("set: { autoISF_max: 1.5 }\nwhen: { time: \"25:00-06:00\" }"))
        assertCode("E07", one("set: { autoISF_max: 1.5 }\nwhen: { time: \"06:00-06:00\" }"))
        assertCode("E07", one("set: { autoISF_max: 1.5 }\nwhen: { time: \"6 to 10\" }"))
    }

    @Test
    fun e08Dates() {
        assertCode("E08", one("set: { autoISF_max: 1.5 }\nwhen: { dates: \"2026-12-05..2026-12-01\" }"))
        assertCode("E08", one("set: { autoISF_max: 1.5 }\nwhen: { dates: \"2026-13-01..2026-12-01\" }"))
        assertCode("E08", one("set: { autoISF_max: 1.5 }\nwhen: { dates: \"01.12.2026\" }"))
    }

    @Test
    fun e09VariantNames() {
        assertCode("E09", "version: 1\nvariants:\n  Max:\n    set: { autoISF_max: 1.5 }")
        assertCode("E09", "version: 1\nvariants:\n  control:\n    set: { autoISF_max: 1.5 }")
        assertCode("E09", "version: 1\nvariants:\n  a:\n    set: { autoISF_max: 1.5 }\n  a:\n    set: { autoISF_max: 1.2 }")
    }

    @Test
    fun e10ChangesNothing() {
        assertCode("E10", one("note: only a note"))
        assertCode("E10", one("set: {}"))
        assertCode("E10", one("rules: []"))
        assertCode("E10", "version: 1\nvariants: {}")
        assertCode("E10", "version: 1")
    }

    @Test
    fun e11PhoneFieldMissing() {
        val e = errors(one("set: { max_iob: 5 }")).single()
        assertEquals("E11", e.code)
        assertTrue(e.message.contains("phone.patient_type"), e.message)
        assertCode("E11", "version: 1\nphone: { patient_type: adult }\nvariants:\n  a:\n    set: { max_daily_safety_multiplier: 4 }")
        // with the phone block the same knob is accepted
        assertTrue(errors("version: 1\nphone: { patient_type: adult }\nvariants:\n  a:\n    set: { max_iob: 5 }").isEmpty())
    }

    @Test
    fun e13Version() {
        assertCode("E13", "variants:\n  a:\n    set: { autoISF_max: 1.5 }")
        assertCode("E13", "version: 2\nvariants:\n  a:\n    set: { autoISF_max: 1.5 }")
    }

    @Test
    fun e14BgUnit() {
        assertCode("E14", one("set: { target_low: \"5.5 mmol\" }"))
        assertCode("E14", one("set: { lgsThreshold: \"70 mg\" }"))
    }

    @Test
    fun everyErrorIsReportedInOnePassWithItsPlace() {
        val yaml = "version: 1\nvariants:\n  a:\n    set: { autoIsf_max: 1.5 }\n  b:\n    set: { autoISF_max: 9 }\n  c:\n    scale: { enable_autoISF: 2 }"
        val e = errors(yaml)
        assertEquals(listOf("E01", "E04", "E06"), e.map { it.code })
        assertEquals(listOf(4, 6, 8), e.map { it.pos!!.line })
        assertFailsWith<VariantFileException> { VariantFile.parse(yaml, "v.yaml") }
    }

    @Test
    fun valuesUnitsAndRules() {
        val f = VariantFile.parse(
            """
            version: 1
            phone:
              patient_type: adult
              max_iob_setting: 7
            variants:
              t:
                note: lower target in the morning, mmol/L
                rules:
                  - when: { time: "06:00-10:00", days: [mon..fri] }
                    set: { target_low: "5.5 mmol/L", target_high: 110 }
                  - when: { tt: true }
                    scale: { autoISF_max: 0.9 }
              d:
                set: { isf: 50 }
            """.trimIndent(), "v.yaml"
        )
        assertEquals(PatientType.ADULT, f.phone.patientType)
        assertEquals(7.0, f.phone.maxIobSetting)
        val t = f.variants[0]
        assertEquals(2, t.rules.size)
        val low = t.rules[0].changes.first { it.knob.name == "target_low" }
        assertEquals(Op.SET, low.op)
        assertEquals(5.5 * Constants.MMOLL_TO_MGDL, low.value as Double, 1e-9)
        assertEquals(Op.SCALE, t.rules[1].changes.single().op)
        // class D is labelled APPROX and warned about (W03)
        val d = f.variants[1]
        assertTrue(d.approx)
        assertEquals("W03", f.warnings.single().code)
    }

    // ---- checks that need loops: W01, W02, W04, W05, E12 ----

    private val inputs by lazy { Fixtures.replayInputs }
    private fun check(yaml: String, loops: List<app.aaps.kusi.whatif.input.LoopInput> = inputs) =
        Pipeline(zone, VariantFile.parse(yaml, "v.yaml")).check(ListSource(loops.map { SourceItem.Loop(it) }), TimeRange())

    @Test
    fun loopWarnings() {
        val storedMax = inputs.map { it.profile.autoISF_max }.distinct().single()
        val c = check(
            """
            version: 1
            variants:
              never:
                set: { autoISF_max: 1.5 }
                when: { dates: "2001-01-01..2001-01-02" }
              noop:
                set: { autoISF_max: $storedMax }
              clamped:
                scale: { autoISF_max: 10 }
              overlap:
                rules:
                  - set: { autoISF_max: 1.2 }
                  - set: { autoISF_max: 1.3 }
            """.trimIndent()
        )
        assertEquals(inputs.size.toLong(), c.loops)
        val w = c.warnings()
        assertEquals(listOf("W01"), w.getValue("never").map { it.code })
        assertEquals(listOf("W02"), w.getValue("noop").map { it.code })
        assertEquals(listOf("W04"), w.getValue("clamped").map { it.code })
        assertEquals(listOf("W05"), w.getValue("overlap").map { it.code })
        assertTrue(c.phoneErrors().isEmpty())
    }

    @Test
    fun e12PhoneValuesMustReproduceTheStoredLoops() {
        // the loops of the most common stored max_iob (the scenarios differ)
        val storedIob = inputs.filter { it.profile.max_iob > 0.0 }.groupingBy { it.profile.max_iob }.eachCount().maxBy { it.value }.key
        val loops = inputs.filter { it.profile.max_iob == storedIob }
        fun file(setting: Double) = "version: 1\nphone: { patient_type: adult, max_iob_setting: $setting }\nvariants:\n  a:\n    set: { max_iob: 1 }"
        assertTrue(check(file(storedIob), loops).phoneErrors().isEmpty())
        val e = check(file(storedIob + 1), loops).phoneErrors().single()
        assertEquals("E12", e.code)
        assertTrue(e.isError)
        assertTrue(e.message.contains("in ${loops.size} loops"), e.message)
        assertNotNull(e.fix)
    }
}
