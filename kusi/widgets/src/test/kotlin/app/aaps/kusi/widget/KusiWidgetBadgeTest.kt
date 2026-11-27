package app.aaps.kusi.widget

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/**
 * KUSI: test app. The badge in front of the profile name must be empty in the real build; only the test build
 * (kusi/testapp/kusi4test.init.gradle) sets it to "TEST".
 */
class KusiWidgetBadgeTest {

    @Test
    fun `the badge is empty in the real build`() {
        val xml = File("src/main/res/values/strings_kusi_widget.xml").readText()
        assertThat(xml).contains("<string name=\"kusi_widget_badge\" translatable=\"false\"></string>")
    }

    @Test
    fun `only the test build sets the badge`() {
        val init = File("../testapp/kusi4test.init.gradle").readText()
        assertThat(init).contains("'kusi_widget_badge'), resValue.newInstance('TEST'")
        val hits = File("src/main/res").walkTopDown().filter { it.isFile && it.readText().contains("kusi_widget_badge") }.toList()
        assertThat(hits.map { it.name }).containsExactly("strings_kusi_widget.xml")
    }
}
