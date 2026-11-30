package app.aaps.kusi.whatif.engine.fakes

import app.aaps.core.keys.interfaces.BooleanNonPreferenceKey
import app.aaps.core.keys.interfaces.BooleanPreferenceKey
import app.aaps.core.keys.interfaces.DoubleNonPreferenceKey
import app.aaps.core.keys.interfaces.DoublePreferenceKey
import app.aaps.core.keys.interfaces.IntNonPreferenceKey
import app.aaps.core.keys.interfaces.IntPreferenceKey
import app.aaps.core.keys.interfaces.LongNonPreferenceKey
import app.aaps.core.keys.interfaces.NonPreferenceKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.keys.interfaces.StringNonPreferenceKey
import app.aaps.core.keys.interfaces.StringPreferenceKey
import app.aaps.core.keys.interfaces.UnitDoublePreferenceKey

/**
 * Preferences backed by a map, with the key's own default when a value is not set. Only typed get/put
 * are answered; everything else is strict. [reads] records every key the AAPS code read, which
 * KnobRegistryTest uses to prove that each pre-step knob really enters the code.
 */
class MapPreferences : Preferences by strict<Preferences>() {

    private val values = HashMap<String, Any>()

    /** Keys the AAPS code read since the last [clearReads], in order of the first read. */
    val reads = LinkedHashSet<String>()

    fun clear() = values.clear()
    fun clearReads() = reads.clear()
    /** Test seam: only KnobRegistryTest lists the mirrored keys. */
    fun snapshot(): Map<String, Any> = HashMap(values)

    private fun <T> read(key: NonPreferenceKey, default: T): T {
        reads += key.key
        @Suppress("UNCHECKED_CAST")
        return (values[key.key] as T?) ?: default
    }

    override fun registerPreferences(keys: List<NonPreferenceKey>) {}

    override fun get(key: BooleanNonPreferenceKey): Boolean = read(key, key.defaultValue)
    override fun get(key: BooleanPreferenceKey): Boolean = read(key, key.defaultValue)
    override fun put(key: BooleanNonPreferenceKey, value: Boolean) { values[key.key] = value }
    override fun get(key: DoubleNonPreferenceKey): Double = read(key, key.defaultValue)
    override fun get(key: DoublePreferenceKey): Double = read(key, key.defaultValue)
    override fun put(key: DoubleNonPreferenceKey, value: Double) { values[key.key] = value }
    override fun get(key: UnitDoublePreferenceKey): Double = read(key, key.defaultValue)
    override fun put(key: UnitDoublePreferenceKey, value: Double) { values[key.key] = value }
    override fun get(key: IntNonPreferenceKey): Int = read(key, key.defaultValue)
    override fun get(key: IntPreferenceKey): Int = read(key, key.defaultValue)
    override fun put(key: IntNonPreferenceKey, value: Int) { values[key.key] = value }
    override fun get(key: LongNonPreferenceKey): Long = read(key, key.defaultValue)
    override fun put(key: LongNonPreferenceKey, value: Long) { values[key.key] = value }
    override fun get(key: StringNonPreferenceKey): String = read(key, key.defaultValue)
    override fun get(key: StringPreferenceKey): String = read(key, key.defaultValue)
    override fun put(key: StringNonPreferenceKey, value: String) { values[key.key] = value }
}
