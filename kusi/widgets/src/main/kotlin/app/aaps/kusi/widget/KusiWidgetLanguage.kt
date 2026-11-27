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
 * setting is not read or changed.
 */
object KusiWidgetLanguage {

    private const val TAG = "KusiWidgetLanguage"

    /** [context] with the phone's languages instead of the app's own. Android 12 has no app language: unchanged. */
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
