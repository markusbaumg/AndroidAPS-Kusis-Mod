package app.aaps.kusi.widget

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import android.util.Log

/**
 * KUSI: phone widgets. The language of the texts the widgets set from code.
 *
 * A widget has two kinds of text. The labels written in the layout ("KH", "Ø Glukose", "24 h") are resolved by the
 * launcher, in the phone's language. The texts set from code ("jetzt", "7 T", the lock texts) are resolved in this
 * app. In 3.4 the application context stayed in the phone's language (the AAPS language setting only wrapped the
 * activities and rh.gs), so both kinds matched. 4.x hands the AAPS language to Android as the app's language
 * (MainApp.applyAppLanguage, LocaleManager), which changes the application context too: with AAPS set to English on
 * a German phone the widget mixed "now" / "7 d" with "KH" / "Ø Glukose". The code-set texts followed whatever app
 * language Android had applied at that moment (none, i.e. the phone's, with Simple mode on or before AAPS first set
 * it), which is why they could change between installations.
 *
 * So the widgets read their texts from a context in the phone's language, as the launcher does. The AAPS language
 * setting is not read or changed. Everything language-dependent goes through that context: the strings with their
 * format arguments, the date and time patterns, and the 12 / 24 h clock (DateFormat.is24HourFormat falls back to the
 * context's language when the phone has no explicit setting). Numbers keep the decimal comma of 3.4 (WidgetLogic).
 *
 * The whole list of phone languages is used, as the launcher uses it, so both pick the same translation: de-CH and
 * de-DE find values-de-rDE, a phone language without a kusi translation (fr-CH) gives English for every text.
 * Read once per broadcast (a widget provider instance lives for one broadcast), so a new phone language shows with the
 * next render. Guarded by KusiWidgetLanguageRenderTest (the real widgets, rendered as 4.x runs them on the phone).
 *
 * KUSI HW10: the screens the widget opens use it too, so they speak the widget's language: the widget settings
 * (KusiWidgetConfigureActivity) and the widget bolus confirmation and explanations (WidgetBolusActivity) wrap their
 * base context with it, the calculator pill's refusal and low-warning toasts (WidgetWizard) read their words from it.
 * The stock bolus wizard the pill opens is AAPS's own screen and stays in the AAPS language (KusiWidgetScreensLanguageTest).
 */
object KusiWidgetLanguage {

    private const val TAG = "KusiWidgetLanguage"

    /**
     * [context] with the phone's languages instead of the app's own. Android 12 has no app language: unchanged. Without
     * an answer from Android (no service, an empty list) also unchanged: the texts then follow the app language.
     */
    fun context(context: Context): Context {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return context
        val system = try {
            context.getSystemService(LocaleManager::class.java)?.systemLocales
        } catch (e: Throwable) {
            Log.e(TAG, "No system languages, the widget texts follow the app language", e)
            null
        }
        return withLocales(context, system)
    }

    /** [context] with [locales] for its resources; [context] itself when there are none or it has them already */
    internal fun withLocales(context: Context, locales: LocaleList?): Context {
        if (locales == null || locales.isEmpty) return context
        val current = context.resources.configuration
        if (current.locales == locales) return context
        return context.createConfigurationContext(Configuration(current).apply { setLocales(locales) })
    }
}
