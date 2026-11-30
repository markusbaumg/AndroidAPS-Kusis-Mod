package app.aaps.kusi

import app.aaps.kusi.widget.KusiWidget
import app.aaps.kusi.widget.WidgetBolusActivity
import app.aaps.kusi.widget.WidgetWizardActivity
import app.aaps.ui.widget.BgGraphWidget
import app.aaps.ui.widget.LockWidget
import app.aaps.ui.widget.SmallWidget
import app.aaps.ui.widget.Widget
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/**
 * KUSI: phone widgets. The kusi widget module's contributions reach the real app graph.
 *
 * A missing member injector is not a build error: Android builds the receiver or activity, the lookup by runtime
 * class finds nothing and `injectMetroMembers` throws, so the widget never loads (see UiMemberInjectorsTest).
 *
 * Each lookup builds a [KusiTestGraph] and closes it, so this class leaves nothing behind in its test JVM.
 */
class KusiWidgetsGraphTest {

    private val injectors get() = KusiTestGraph().use { it.root.contributedMemberInjectors }

    @Test
    fun `the kusi widgets and their activities have injectors`() {
        assertThat(injectors.keys).containsAtLeast(KusiWidget::class, LockWidget::class, WidgetBolusActivity::class, WidgetWizardActivity::class)
    }

    @Test
    fun `the stock widgets keep their injectors next to the kusi ones`() {
        assertThat(injectors.keys).containsAtLeast(Widget::class, BgGraphWidget::class, SmallWidget::class)
    }

    /**
     * The three hooks of KUSI_PATCHES.md in ComposeMainActivity. Without them the calculator pill arms a request that
     * nothing opens; nothing else fails, so a port update that drops one is caught here. Compared with collapsed
     * whitespace, so a reformat does not break it.
     */
    @Test
    fun `the widget wizard hooks are present in the main activity`() {
        val source = normalized(findSource("app/src/main/kotlin/app/aaps/ComposeMainActivity.kt").readText())
        assertThat(source).contains("@Inject lateinit var kusiWidgetWizard: app.aaps.kusi.widget.WidgetWizard // KUSI: widget wizard")
        assertThat(source).contains("kusiWidgetWizard.attach(this, savedInstanceState) // KUSI: widget wizard")
        assertThat(source).contains("kusiWidgetWizard.afterAppProtection(this, result, { navController }, ::handleNavigationRequest) // KUSI: widget wizard")
        // The open hook is its own line in the callback of the APPLICATION protection (it uses `result`, so outside the
        // callback it would not compile), after the stock if-block, which stays as it is (no else added to it)
        val protection = source.indexOf("protectionCheck.requestProtection(ProtectionCheck.Protection.APPLICATION) { result ->")
        val open = source.indexOf("kusiWidgetWizard.afterAppProtection(")
        assertThat(protection).isAtLeast(0)
        assertThat(open).isGreaterThan(protection)
        val between = source.substring(protection, open)
        assertThat(between).contains("if (result != ProtectionResult.GRANTED) { mainViewModel.setShowAuthFailedDialog(true) } ")
        assertThat(between).doesNotContain("fun ")
        assertThat(source).doesNotContain("} else kusiWidgetWizard")
    }

    private fun normalized(text: String) = text.replace(Regex("\\s+"), " ")

    /** Test working directories differ between Gradle and IDE runs, so walk up to find the repository file. */
    private fun findSource(path: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val f = File(dir, path)
            if (f.isFile) return f
            val inModule = File(dir, path.removePrefix("app/"))
            if (dir.name == "app" && inModule.isFile) return inModule
            dir = dir.parentFile
        }
        error("Cannot locate $path from ${File("").absolutePath}")
    }
}
