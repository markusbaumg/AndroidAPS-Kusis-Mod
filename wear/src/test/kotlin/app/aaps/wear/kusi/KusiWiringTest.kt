package app.aaps.wear.kusi

import app.aaps.wear.watchfaces.common.KusiFaces
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/**
 * KUSI: watch faces. Guards the thin hooks that wire the kusi faces into the stock 4.x wear app (KUSI_PATCHES.md):
 * - the manifest declares the three face services under their 3.4 class names, and the two kusi activities;
 * - every kusi class that injects itself (`injectMetroMembers(this)`) has an entry in [KusiWearMemberInjectors]
 *   (a missing one is a crash on the watch: injectMetroMembers throws, the face never starts);
 * - the hooks in the stock files are present and marked.
 * Source scans, like the stock WearMemberInjectorsTest: the test runs with the module directory as working directory.
 */
class KusiWiringTest {

    private val main = File("src/main").absoluteFile
    private val kotlinRoot = File(main, "kotlin/app/aaps/wear")
    private val manifest by lazy { File(main, "AndroidManifest.xml").readText() }

    /** Kusi-owned sources (new files of this port), the only place where kusi entry points live. */
    private val kusiSources: List<File> by lazy {
        listOf("kusi", "watchfaces/common", "watchfaces/halo", "watchfaces/glass", "watchfaces/orbit")
            .flatMap { File(kotlinRoot, it).walkTopDown().filter { f -> f.isFile && f.extension == "kt" }.toList() } +
            listOf("watchfaces/HaloWatchface.kt", "interaction/actions/QuickBolusActivity.kt").map { File(kotlinRoot, it) }
    }

    @Test
    fun `the manifest declares the three faces as watch face services`() {
        KusiFaces.Face.entries.forEach { face ->
            val relative = face.className.removePrefix("app.aaps.wear")
            val service = serviceBlock(relative)
            assertThat(service).contains("android.permission.BIND_WALLPAPER")
            assertThat(service).contains("com.google.android.wearable.watchface.category.WATCH_FACE")
            assertThat(service).contains("android.service.wallpaper.WallpaperService")
            assertThat(service).contains("androidx.wear.watchface.editor.action.WATCH_FACE_EDITOR")
        }
    }

    @Test
    fun `the quick-bolus picker and the settings screen are declared and not exported`() {
        listOf(".interaction.actions.QuickBolusActivity", ".kusi.KusiFaceSettingsActivity").forEach { name ->
            val block = activityBlock(name)
            assertThat(block).contains("android:exported=\"false\"")
        }
    }

    @Test
    fun `the manifest block is marked`() {
        assertThat(manifest).contains("<!-- KUSI: watch faces (begin)")
        assertThat(manifest).contains("<!-- KUSI: watch faces (end) -->")
    }

    @Test
    fun `every self-injecting kusi class has a member injector entry`() {
        val injectorSource = File(kotlinRoot, "kusi/KusiWearMemberInjectors.kt").readText()
        val keyed = CLASS_KEY.findAll(injectorSource).map { it.groupValues[1] }.toSet()
        val injecting = kusiSources
            .filter { it.name != "KusiWearMemberInjectors.kt" && it.readText().contains("injectMetroMembers(this)") }
            .flatMap { f -> CONCRETE_CLASS.findAll(f.readText()).map { it.groupValues[1] } }
            .toSet()
        assertThat(injecting).containsAtLeast("HaloWatchface", "GlassWatchface", "OrbitWatchface", "QuickBolusActivity")
        assertThat(keyed).containsAtLeastElementsIn(injecting)
    }

    @Test
    fun `the hooks in the stock files are present and marked`() {
        fun src(path: String) = File(kotlinRoot, path).readText()
        assertThat(src("comm/DataHandlerWear.kt")).contains("// KUSI: active complications")
        assertThat(src("comm/DataHandlerWear.kt")).contains("ActiveComplications.boundOnly(")
        val base = src("complications/ModernBaseComplicationProviderService.kt")
        assertThat(base).contains("// KUSI: active complications (begin)")
        assertThat(base).contains("ActiveComplications.activated(this, javaClass.name, complicationInstanceId)")
        assertThat(base).contains("ActiveComplications.deactivated(this, javaClass.name, complicationInstanceId)")
        assertThat(base).contains("ActiveComplications.activated(this, javaClass.name, request.complicationInstanceId)")
        assertThat(src("interaction/ConfigurationActivity.kt")).contains("KusiFaceSettings.fragmentFor(watchfaceComponentName?.className)")
        val menu = src("interaction/menus/PreferenceMenuActivity.kt")
        assertThat(menu).contains("KusiFaceSettings.menuFace(sp)")
        assertThat(menu).contains("KusiFaceSettings.openFromMenu(this, sp, position)")
        assertThat(Regex("// KUSI: watch faces").findAll(menu).count()).isEqualTo(2)
    }

    private fun serviceBlock(relativeName: String): String = block("service", relativeName)

    private fun activityBlock(relativeName: String): String = block("activity", relativeName)

    /** The `<tag ... android:name="relativeName" ...>` element up to its end tag (or self-close). */
    private fun block(tag: String, relativeName: String): String {
        val start = manifest.indexOf("android:name=\"$relativeName\"")
        assertThat(start).isAtLeast(0)
        val open = manifest.lastIndexOf("<$tag", start)
        assertThat(open).isAtLeast(0)
        val openEnd = manifest.indexOf('>', start)
        assertThat(openEnd).isGreaterThan(start)
        if (manifest[openEnd - 1] == '/') return manifest.substring(open, openEnd + 1) // <tag ... />
        val endTag = manifest.indexOf("</$tag>", openEnd)
        assertThat(endTag).isGreaterThan(openEnd)
        return manifest.substring(open, endTag)
    }

    private companion object {

        val CLASS_KEY = Regex("""@ClassKey\((\w+)::class\)""")
        val CONCRETE_CLASS = Regex("""(?m)^class (\w+)""")
    }
}
