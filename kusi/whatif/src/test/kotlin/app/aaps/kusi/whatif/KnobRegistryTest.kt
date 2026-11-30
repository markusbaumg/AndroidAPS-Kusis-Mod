package app.aaps.kusi.whatif

import app.aaps.core.interfaces.aps.OapsProfileAutoIsf
import app.aaps.core.keys.BooleanKey
import app.aaps.core.keys.IntKey
import app.aaps.core.keys.interfaces.DoublePreferenceKey
import app.aaps.core.keys.interfaces.IntPreferenceKey
import app.aaps.kusi.whatif.engine.PluginHost
import app.aaps.kusi.whatif.engine.Settings
import app.aaps.kusi.whatif.engine.WhatIfEngine
import app.aaps.kusi.whatif.engine.fakes.MapPreferences
import app.aaps.kusi.whatif.golden.SyntheticLoops
import app.aaps.kusi.whatif.variants.KnobClass
import app.aaps.kusi.whatif.variants.KnobType
import app.aaps.kusi.whatif.variants.Knobs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The knob table (DESIGN 5.3, 5.4) still matches the AAPS keys and OapsProfileAutoIsf. */
class KnobRegistryTest {

    private val profileFields = OapsProfileAutoIsf.serializer().descriptor.let { d -> (0 until d.elementsCount).map { d.getElementName(it) }.toSet() }

    @Test
    fun namesAreUniqueAndEveryClassIsPresent() {
        assertEquals(Knobs.all.size, Knobs.all.map { it.name }.toSet().size)
        for (c in KnobClass.entries) assertTrue(Knobs.all.any { it.cls == c }, "no knob of class $c")
        assertTrue(Knobs.all.filter { it.cls == KnobClass.D }.none { it.cls.exact }, "class D is APPROX")
        assertTrue(Knobs.unsupported.keys.none { Knobs.find(it) != null }, "a knob is also listed as unsupported")
    }

    @Test
    fun profileFieldsExistAndRoundTrip() {
        for (k in Knobs.all) {
            k.profileField?.let { assertTrue(it in profileFields, "${k.name}: no profile field $it") }
            val write = k.write ?: continue
            val read = assertNotNull(k.read, "${k.name} writes but cannot read")
            val p = SyntheticLoops.baseProfile()
            val v: Any = when {
                k.type == KnobType.BOOLEAN -> !(read(p) as Boolean)
                k.type == KnobType.INT     -> ((k.min ?: 0.0) + 1).toInt()
                read(p) is Int             -> (k.min ?: 0.0) + 1.0      // stored as a whole number (lgsThreshold)
                else                       -> (k.min ?: 0.0) + 0.25
            }
            write(p, v)
            val back = read(p)
            when (v) {
                is Boolean -> assertEquals(v, back, k.name)
                else       -> assertEquals((v as Number).toDouble(), (back as Number).toDouble(), 1e-9, k.name)
            }
        }
    }

    @Test
    fun rangesComeFromTheAapsKeys() {
        for (k in Knobs.all) {
            when (val key = k.key) {
                is DoublePreferenceKey -> if (k.type == KnobType.DOUBLE) {
                    assertEquals(key.min, k.min, k.name); assertEquals(key.max, k.max, k.name)
                }

                is IntPreferenceKey    -> {
                    assertEquals(key.min.toDouble(), k.min, k.name); assertEquals(key.max.toDouble(), k.max, k.name)
                }

                else                   -> {}
            }
        }
    }

    /**
     * Every preference the pre-step reads is mirrored from the profile (so a knob reaches it), or is one of the
     * text-only keys the engine sets itself. A key the plugin starts to read upstream fails here.
     */
    @Test
    fun everyPreferenceThePreStepReadsIsMirrored() {
        val mirrored = MapPreferences().also { Settings.mirror(it, SyntheticLoops.baseProfile()) }.snapshot().keys
        val textOnly = setOf(BooleanKey.ApsAutoIsfParabolaSmoothed.key, IntKey.ApsAutoIsfParabolaMinMinutes.key)
        val host = PluginHost()
        val engine = WhatIfEngine(host)
        val reads = LinkedHashSet<String>()
        for (input in Fixtures.replayInputs) {
            host.preferences.clearReads()
            engine.run(input)
            reads += host.preferences.reads
        }
        val unknown = reads - mirrored - textOnly
        assertTrue(unknown.isEmpty(), "pre-step reads preferences that are not mirrored: $unknown")
        // and every class A knob with a key is mirrored and was read (DESIGN 8, acceptance 2); class D keys too
        for (k in Knobs.all.filter { (it.cls == KnobClass.A || it.cls == KnobClass.D) && it.key != null }) {
            assertTrue(k.keyName in mirrored, "${k.name} not mirrored")
            assertTrue(k.keyName in reads, "${k.name} was never read by the pre-step")
        }
    }
}
