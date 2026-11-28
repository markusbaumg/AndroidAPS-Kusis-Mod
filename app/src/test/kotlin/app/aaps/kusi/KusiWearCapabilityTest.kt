package app.aaps.kusi

import app.aaps.plugins.sync.wear.wearintegration.DataLayerListenerServiceMobile
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test
import org.w3c.dom.Element
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Properties
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory

/**
 * KUSI: wear capability. Phone and watch find each other through Wear OS capabilities: Play services reads
 * each app's string-array resource `android_wear_capabilities` by name, and the other side asks
 * `CapabilityClient.getCapability(<name>, FILTER_REACHABLE)` for the nodes that declare it.
 *
 * The watch asks for `androidaps_mobile` (`DataLayerListenerServiceWear.PHONE_CAPABILITY`) before it sends anything
 * to the phone and before the faces and the quick bolus screen enable the bolus. Upstream commit 845f6ce844 moved
 * the phone's `res/values/wear.xml` to `res/xml/wear.xml`, where it compiles to an XML file (`xml/wear`) and not to
 * `array/android_wear_capabilities`. Nothing failed - the build, lint and every test stayed green - but the phone
 * stopped declaring the capability: the watch found no node, dropped every message to the phone ("No node
 * selected") and said "phone not connected" on bolus, while phone-to-watch data kept arriving. The fix is
 * `app/src/main/res/values/kusi_wear_capabilities.xml`.
 *
 * This reads the merged, linked resource table of the unit test variant (the `resources.arsc` AGP builds for unit
 * tests, `isIncludeAndroidResources`), so it sees what the APK carries, not what one source file says.
 */
class KusiWearCapabilityTest {

    @Test
    fun `the phone app declares the capability the watch looks for`() {
        val watchLooksFor = watchPhoneCapability()
        assertWithMessage("PHONE_CAPABILITY in $WEAR_SERVICE").that(watchLooksFor).isEqualTo(PHONE_CAPABILITY)

        val arrays = ArscStringArrays.read(mergedResourceTable())
        // The reader itself works: other string-arrays decode to plain strings, so a miss below is a real miss.
        assertWithMessage("other string-arrays decoded from the merged resource table")
            .that(arrays.filterKeys { it != CAPABILITIES }.values.flatten().any { v -> v.isNotEmpty() && v.all { it.isNotEmpty() } })
            .isTrue()

        val declared = arrays[CAPABILITIES]
        assertWithMessage(
            "array/$CAPABILITIES in the merged phone resources (a file under res/xml is not an array resource)"
        ).that(declared).isNotNull()
        declared!!.forEach { assertThat(it).containsExactly(watchLooksFor) }
    }

    /** The other direction, same failure class: the phone looks for `androidaps_wear` before it messages the watch. */
    @Test
    fun `the watch app declares the capability the phone looks for in res values`() {
        val values = File(repoRoot(), "wear/src/main/res/values")
        val declared = values.listFiles { f -> f.extension == "xml" }.orEmpty().sorted().flatMap { stringArrayItems(it, CAPABILITIES) }
        assertThat(declared).containsExactly(DataLayerListenerServiceMobile.WEAR_CAPABILITY)
    }

    private fun watchPhoneCapability(): String {
        val source = File(repoRoot(), WEAR_SERVICE).readText()
        return Regex("""const\s+val\s+PHONE_CAPABILITY\s*=\s*"([^"]*)"""").find(source)?.groupValues?.get(1)
            ?: error("PHONE_CAPABILITY not found in $WEAR_SERVICE")
    }

    private fun mergedResourceTable(): ByteArray {
        val config = javaClass.classLoader.getResourceAsStream("com/android/tools/test_config.properties")
            ?: error("No test_config.properties on the classpath: run through Gradle (isIncludeAndroidResources)")
        val path = Properties().apply { config.use { load(it) } }.getProperty("android_resource_apk")
            ?: error("test_config.properties has no android_resource_apk")
        val apk = File(path).takeIf { it.isAbsolute } ?: File(moduleDir(), path)
        return ZipFile(apk).use { zip -> zip.getInputStream(zip.getEntry("resources.arsc")).use { it.readBytes() } }
    }

    private fun stringArrayItems(file: File, name: String): List<String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val arrays = doc.getElementsByTagName("string-array")
        return (0 until arrays.length).map { arrays.item(it) as Element }.filter { it.getAttribute("name") == name }.flatMap { array ->
            val items = array.getElementsByTagName("item")
            (0 until items.length).map { items.item(it).textContent.trim() }
        }
    }

    /** Test working directories differ between Gradle and IDE runs, so walk up to find the module and the repo. */
    private fun moduleDir(): File = walkUp { File(it, "src/main/AndroidManifest.xml").isFile && File(it, "src/test/kotlin/app/aaps/kusi").isDirectory }

    private fun repoRoot(): File = walkUp { File(it, WEAR_SERVICE).isFile }

    private fun walkUp(match: (File) -> Boolean): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            if (match(dir)) return dir
            File(dir, "app").takeIf { match(it) }?.let { return it }
            dir = dir.parentFile
        }
        error("Not found walking up from ${File("").absolutePath}")
    }

    /**
     * Minimal reader for the string-arrays of a compiled `resources.arsc` (ResTable chunks, as in the platform's
     * ResourceTypes.h): name -> one value list per configuration. A value that is not an inline string is returned
     * as a placeholder, so it can never pass as the expected capability.
     */
    private object ArscStringArrays {

        private const val RES_STRING_POOL_TYPE = 0x0001
        private const val RES_TABLE_TYPE = 0x0002
        private const val RES_TABLE_PACKAGE_TYPE = 0x0200
        private const val RES_TABLE_TYPE_TYPE = 0x0201
        private const val TYPE_FLAG_SPARSE = 0x01
        private const val TYPE_FLAG_OFFSET16 = 0x02
        private const val ENTRY_FLAG_COMPLEX = 0x0001
        private const val ENTRY_FLAG_COMPACT = 0x0008
        private const val VALUE_TYPE_STRING = 0x03

        fun read(bytes: ByteArray): Map<String, List<List<String>>> {
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            check(buf.u16(0) == RES_TABLE_TYPE) { "not a resource table" }
            val out = linkedMapOf<String, MutableList<List<String>>>()
            var globalStrings: StringPool? = null
            forEachChunk(buf, buf.u16(2), buf.getInt(4)) { type, pos ->
                when (type) {
                    RES_STRING_POOL_TYPE   -> globalStrings = StringPool(buf, pos)
                    RES_TABLE_PACKAGE_TYPE -> readPackage(buf, pos, checkNotNull(globalStrings) { "package before the value string pool" }, out)
                }
            }
            return out
        }

        private fun readPackage(buf: ByteBuffer, start: Int, values: StringPool, out: MutableMap<String, MutableList<List<String>>>) {
            // ResTable_package: header(8) id(4) name(256) typeStrings(4) lastPublicType(4) keyStrings(4) ...
            val typeNames = StringPool(buf, start + buf.getInt(start + 268))
            val keyNames = StringPool(buf, start + buf.getInt(start + 276))
            forEachChunk(buf, start + buf.u16(start + 2), start + buf.getInt(start + 4)) { type, pos ->
                if (type == RES_TABLE_TYPE_TYPE && typeNames[buf.u8(pos + 8) - 1] == "array") readArrays(buf, pos, values, keyNames, out)
            }
        }

        private fun readArrays(buf: ByteBuffer, start: Int, values: StringPool, keys: StringPool, out: MutableMap<String, MutableList<List<String>>>) {
            // ResTable_type: header(8) id(1) flags(1) reserved(2) entryCount(4) entriesStart(4) config...
            val flags = buf.u8(start + 9)
            val count = buf.getInt(start + 12)
            val entries = start + buf.getInt(start + 16)
            val table = start + buf.u16(start + 2)
            val offsets = when {
                flags and TYPE_FLAG_SPARSE != 0   -> (0 until count).map { buf.u16(table + it * 4 + 2) * 4 }
                flags and TYPE_FLAG_OFFSET16 != 0 -> (0 until count).map { buf.u16(table + it * 2) }.filter { it != 0xffff }.map { it * 4 }
                else                              -> (0 until count).map { buf.getInt(table + it * 4) }.filter { it != -1 }
            }
            for (offset in offsets) {
                val entry = entries + offset
                val entryFlags = buf.u16(entry + 2)
                if (entryFlags and ENTRY_FLAG_COMPACT != 0 || entryFlags and ENTRY_FLAG_COMPLEX == 0) continue
                // ResTable_map_entry: size(2) flags(2) key(4) parent(4) count(4), then count x ResTable_map(12)
                val items = (0 until buf.getInt(entry + 12)).map { i ->
                    val map = entry + buf.u16(entry) + i * 12
                    val dataType = buf.u8(map + 7)
                    val data = buf.getInt(map + 8)
                    if (dataType == VALUE_TYPE_STRING) values[data] else "<value type 0x%02x data 0x%08x>".format(dataType, data)
                }
                out.getOrPut(keys[buf.getInt(entry + 4)]) { mutableListOf() }.add(items)
            }
        }

        private inline fun forEachChunk(buf: ByteBuffer, from: Int, to: Int, action: (type: Int, pos: Int) -> Unit) {
            var pos = from
            while (pos < to) {
                val size = buf.getInt(pos + 4)
                check(size > 0) { "bad chunk at $pos" }
                action(buf.u16(pos), pos)
                pos += size
            }
        }

        /** ResStringPool, decoded on demand. */
        private class StringPool(private val buf: ByteBuffer, private val start: Int) {

            // ResStringPool_header: header(8) stringCount(4) styleCount(4) flags(4) stringsStart(4) stylesStart(4)
            private val count = buf.getInt(start + 8)
            private val utf8 = buf.getInt(start + 16) and 0x100 != 0
            private val strings = start + buf.getInt(start + 20)
            private val index = start + buf.u16(start + 2)

            init {
                check(buf.u16(start) == RES_STRING_POOL_TYPE) { "no string pool at $start" }
            }

            operator fun get(i: Int): String {
                check(i in 0 until count) { "string $i outside the pool ($count)" }
                val p = strings + buf.getInt(index + i * 4)
                val bytes = buf.array()
                return if (utf8) {
                    // UTF-8: UTF-16 length (1 or 2 bytes, not needed), byte length (1 or 2 bytes), bytes
                    val q = p + if (buf.u8(p) and 0x80 != 0) 2 else 1
                    val first = buf.u8(q)
                    if (first and 0x80 != 0) String(bytes, q + 2, ((first and 0x7f) shl 8) or buf.u8(q + 1), Charsets.UTF_8)
                    else String(bytes, q + 1, first, Charsets.UTF_8)
                } else {
                    // UTF-16: char count (1 or 2 units), chars
                    val first = buf.u16(p)
                    if (first and 0x8000 != 0) String(bytes, p + 4, (((first and 0x7fff) shl 16) or buf.u16(p + 2)) * 2, Charsets.UTF_16LE)
                    else String(bytes, p + 2, first * 2, Charsets.UTF_16LE)
                }
            }
        }

        private fun ByteBuffer.u8(pos: Int) = get(pos).toInt() and 0xff
        private fun ByteBuffer.u16(pos: Int) = getShort(pos).toInt() and 0xffff
    }

    private companion object {

        const val CAPABILITIES = "android_wear_capabilities"
        const val PHONE_CAPABILITY = "androidaps_mobile"
        const val WEAR_SERVICE = "wear/src/main/kotlin/app/aaps/wear/comm/DataLayerListenerServiceWear.kt"
    }
}
