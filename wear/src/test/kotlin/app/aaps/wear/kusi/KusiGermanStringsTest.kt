package app.aaps.wear.kusi

import android.app.Application
import org.robolectric.RuntimeEnvironment
import app.aaps.wear.R
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * KUSI: language. The owner's watch runs in German (de-CH): no English word may show on the screens he uses. The stock
 * port lacks German for some wear strings; `values-de/strings_kusi_stock_de.xml` fills them.
 *
 * - [everyWordyWearStringHasGerman]: every translatable string of the wear module that contains a word has German
 *   (values-de or values-de-rDE), except the listed names (complication data source names and the Data Layer
 *   channel name, kept in English on purpose). A port update that adds an English-only string fails here.
 * - [confirmPageResolvesGermanOnASwissWatch]: the calculation card of the wizard confirm page in de-CH.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "de-rCH")
class KusiGermanStringsTest {

    private val res = File("src/main/res").absoluteFile

    @Test
    fun everyWordyWearStringHasGerman() {
        val english = strings(res.resolve("values"))
        val german = strings(res.resolve("values-de")) + strings(res.resolve("values-de-rDE"))
        val missing = english.filter { (name, text) -> name !in german && name !in ENGLISH_ON_PURPOSE && WORD.containsMatchIn(text) }
        assertWithMessage("wear strings without German").that(missing.keys).isEmpty()
    }

    @Test
    fun confirmPageResolvesGermanOnASwissWatch() {
        val context = RuntimeEnvironment.getApplication()
        assertThat(context.getString(R.string.wizard_result_new_iob, "2,10")).isEqualTo("IOB danach: 2,10 U")
        assertThat(context.getString(R.string.wizard_result_carbs, 30)).isEqualTo("KH (30 g)")
        assertThat(context.getString(R.string.wizard_result_subtotal)).isEqualTo("Zwischensumme")
        assertThat(context.getString(R.string.constraint_applied)).isEqualTo("Beschränkung angewendet!")
        // from the stock German, reached through the de-DE fallback of a de-CH watch
        assertThat(context.getString(R.string.wizard_calculation)).isEqualTo("Berechnung")
    }

    /** name -> text of the translatable <string>s of all xml files in [dir]. */
    private fun strings(dir: File): Map<String, String> {
        val out = HashMap<String, String>()
        dir.listFiles { f -> f.name.endsWith(".xml") }?.forEach { f ->
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f)
            val nodes = doc.getElementsByTagName("string")
            for (i in 0 until nodes.length) {
                val e = nodes.item(i) as Element
                if (e.getAttribute("translatable") == "false") continue
                out[e.getAttribute("name")] = e.textContent
            }
        }
        return out
    }

    private companion object {

        /** Three letters in a row outside a format specifier: a word that would show in English. */
        val WORD = Regex("""(?<!%\d\$)(?<![%\d$.])[A-Za-z]{3,}""")

        val ENGLISH_ON_PURPOSE = setOf(
            "label_watchface_custom_ambient",
            "datalayer_notification_title",
            "complication_full_status", "complication_full_status_flipped",
            "complication_blood_glucose_large", "complication_blood_glucose_ext1", "complication_blood_glucose_ext2",
            "complication_bg_graph", "complication_cwf_ambient_bg", "complication_cwf_ambient_status",
            "complication_cwf_lower", "complication_cwf_upper",
            "complication_br_cob_iob", "complication_br_cob_iob_ext1", "complication_br_cob_iob_ext2",
            "complication_br_iob", "complication_br_tt", "complication_cob_iob", "complication_cob_icon",
            "complication_cob_detailed", "complication_iob_icon", "complication_iob_detailed",
            "complication_uploader_phone_battery",
            // read the same in German
            "action_insulin_units", "loop_status_basal_rate", "loop_status_smb_text", "wizard_settings_format",
            "wizard_result_cob", "action_minutes_format", "wizard_result_carb_time", "eat_reminder_extend",
            "wizard_carbs_with_time",
        )
    }
}
