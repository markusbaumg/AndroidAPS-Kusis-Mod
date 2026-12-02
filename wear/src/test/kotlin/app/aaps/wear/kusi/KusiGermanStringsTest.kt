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
 * KUSI: language. On a watch in German (de-CH, de-DE) no English word may show on the watch screens. The stock
 * port lacks German for some wear strings; `values-de/strings_kusi_stock_de.xml` fills them.
 *
 * - [everyWordyWearStringHasGerman]: every translatable string of the wear module that contains a word has German
 *   (values-de or values-de-rDE), except the listed names (complication data source names and the Data Layer
 *   channel name, kept in English on purpose). A port update that adds an English-only string fails here.
 * - [confirmPageResolvesGermanOnASwissWatch]: the calculation card of the wizard confirm page in de-CH.
 * - [termsAreThePhonesGerman]: a mode or label the phone also names reads the same on the watch, word for word.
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
        assertThat(context.getString(R.string.wizard_result_new_iob, "2,10")).isEqualTo("IOB danach: 2,10 IE") // KUSI IF05
        assertThat(context.getString(R.string.wizard_insulin_format, "0,50")).isEqualTo("0,50 IE")
        assertThat(context.getString(R.string.wizard_result_carbs, 30)).isEqualTo("KH (30 g)")
        assertThat(context.getString(R.string.wizard_result_subtotal)).isEqualTo("Zwischensumme")
        assertThat(context.getString(R.string.constraint_applied)).isEqualTo("Beschränkung angewendet!")
        // from the stock German, reached through the de-DE fallback of a de-CH watch
        assertThat(context.getString(R.string.wizard_calculation)).isEqualTo("Berechnung")
    }

    /**
     * KUSI IF05 (review F1): the stock watch screens say "IE" too, so the wizard page's adjusted total, the input label
     * before a confirm and the confirm itself use one unit word. The stock IOB complications append the unit to the
     * phone's two-decimal IOB: realistic values stay within the 7 characters of a short text.
     */
    @Test
    fun stockInsulinUnitIsIeOnASwissWatch() {
        val context = RuntimeEnvironment.getApplication()
        val unit = context.getString(R.string.insulin_unit_short)
        assertThat(unit).isEqualTo("IE")
        assertThat(context.getString(R.string.action_insulin_units)).isEqualTo("Insulin [IE]")
        assertThat(context.getString(R.string.loop_status_smb, 0.5)).endsWith(" IE")
        assertThat(context.getString(R.string.loop_status_tbr_rate, 0.85, 120)).endsWith(" IE/h (120%)")
        assertThat(context.getString(R.string.quick_wizard_tile_insulin, 1.5)).endsWith(" IE")
        listOf("0.00", "-0.35", "9.99", "12.35", "-9.99").forEach { iob ->
            assertWithMessage("IOB complication $iob$unit").that((iob + unit).length).isAtMost(7)
        }
    }

    @Test
    fun termsAreThePhonesGerman() {
        val watch = strings(res.resolve("values-de-rDE")) + strings(res.resolve("values-de"))
        val phone = PHONE_GERMAN.map { strings(File(it).absoluteFile) }.reduce { acc, m -> acc + m }
        PHONE_TERMS.forEach { (watchName, phoneName) ->
            assertWithMessage("watch $watchName vs phone $phoneName").that(watch[watchName]).isEqualTo(phone[phoneName])
        }
        val context = RuntimeEnvironment.getApplication()
        assertThat(context.getString(R.string.loop_status_lgs)).isEqualTo("Unterbrechung bei niedrigem BZ (LGS)")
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

        /** The phone's German (the wear module's tests run in wear/). */
        val PHONE_GERMAN = listOf(
            "../core/ui/src/androidMain/res/values-de-rDE",
            "../core/interfaces/src/androidMain/res/values-de-rDE",
            "../plugins/sync/src/androidMain/res/values-de-rDE",
        )

        /** watch string -> the phone string for the same thing. */
        val PHONE_TERMS = mapOf(
            "loop_status_lgs" to "lowglucosesuspend",
            "loop_status_dst_suspended" to "loop_suspended_by_dst",
            "loop_status_suspended" to "loopsuspended",
            "loop_status_pump_suspended" to "pumpsuspended",
            "loop_status_last_enact" to "last_enact",
            "running_mode_resume" to "resumeloop",
            "wizard_result_subtotal" to "wizard_subtotal",
            "constraint_applied" to "constraint_applied",
        )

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
            "loop_status_basal_rate", "loop_status_smb_text", "wizard_settings_format",
            "wizard_result_cob", "action_minutes_format", "wizard_result_carb_time", "eat_reminder_extend",
            "wizard_carbs_with_time",
        )
    }
}
