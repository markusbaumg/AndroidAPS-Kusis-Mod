package app.aaps.kusi.widget

import android.content.Context
import android.content.ContextWrapper
import android.app.LocaleManager
import android.os.LocaleList
import app.aaps.kusi.widgets.R
import app.aaps.ui.widget.LockWidget
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config as RConfig

/**
 * The texts the widgets set from code are in the phone's language, like the labels the launcher resolves from the
 * layout, also when Android shows the app itself in another language (AAPS language "en" on a German phone).
 */
@RunWith(RobolectricTestRunner::class)
@RConfig(sdk = [35], qualifiers = "en-rUS")
class KusiWidgetLanguageTest {

    /** The app as Android runs it with the AAPS language English: its resources are English */
    private val app: Context get() = RuntimeEnvironment.getApplication()

    /** The same app on a phone whose own languages are [tags] */
    private fun onPhone(tags: String): Context {
        val localeManager: LocaleManager = mock()
        whenever(localeManager.systemLocales).thenReturn(LocaleList.forLanguageTags(tags))
        return object : ContextWrapper(app) {
            override fun getSystemService(name: String): Any? = if (name == Context.LOCALE_SERVICE) localeManager else super.getSystemService(name)
        }
    }

    private fun set(target: Any, name: String, value: Any?) {
        val f = target.javaClass.getDeclaredField(name)
        f.isAccessible = true
        f.set(target, value)
    }

    @Test
    fun `the app context itself is English here`() {
        assertThat(app.getString(R.string.kusi_widget_age_now)).isEqualTo("now")
        assertThat(app.getString(R.string.kusi_widget_tir_days, 7)).isEqualTo("7 d")
    }

    @Test
    fun `German phone, English app - the code-set texts are German like the layout labels`() {
        val texts = KusiWidgetLanguage.context(onPhone("de-DE"))
        assertThat(texts.getString(R.string.kusi_widget_age_now)).isEqualTo("jetzt")
        assertThat(texts.getString(R.string.kusi_widget_tir_days, 7)).isEqualTo("7 T")
        assertThat(texts.getString(R.string.kusi_widget_tir_days, 14)).isEqualTo("14 T")
        // the labels the launcher resolves from the layout, in the same language
        assertThat(texts.getString(R.string.kusi_widget_cob)).isEqualTo("KH")
        assertThat(texts.getString(R.string.kusi_widget_mean_glucose)).isEqualTo("Ø Glukose")
        assertThat(texts.resources.configuration.locales[0].language).isEqualTo("de")
        // the app's own context is not changed
        assertThat(app.getString(R.string.kusi_widget_age_now)).isEqualTo("now")
    }

    @Test
    fun `a German phone of another country gets the German texts too`() {
        assertThat(KusiWidgetLanguage.context(onPhone("de-CH")).getString(R.string.kusi_widget_age_now)).isEqualTo("jetzt")
    }

    @Test
    fun `English phone - English, and the context is used as it is`() {
        val phone = onPhone("en-US")
        assertThat(KusiWidgetLanguage.context(phone)).isSameInstanceAs(phone)
        assertThat(KusiWidgetLanguage.context(phone).getString(R.string.kusi_widget_age_now)).isEqualTo("now")
    }

    @Test
    fun `no system languages or a failing service - the context is used as it is`() {
        assertThat(KusiWidgetLanguage.withLocales(app, null)).isSameInstanceAs(app)
        assertThat(KusiWidgetLanguage.withLocales(app, LocaleList.getEmptyLocaleList())).isSameInstanceAs(app)
        val broken = object : ContextWrapper(app) {
            override fun getSystemService(name: String): Any? = if (name == Context.LOCALE_SERVICE) throw SecurityException("test") else super.getSystemService(name)
        }
        assertThat(KusiWidgetLanguage.context(broken)).isSameInstanceAs(broken)
    }

    @Test
    fun `the home widget reads its texts in the phone's language`() {
        val widget = KusiWidget()
        set(widget, "appContext", onPhone("de-DE"))
        val gs = KusiWidget::class.java.getDeclaredMethod("gs", Int::class.javaPrimitiveType, Array<Any>::class.java).also { it.isAccessible = true }
        assertThat(gs.invoke(widget, R.string.kusi_widget_age_now, emptyArray<Any>())).isEqualTo("jetzt")
        assertThat(gs.invoke(widget, R.string.kusi_widget_tir_days, arrayOf<Any>(7))).isEqualTo("7 T")
    }

    @Test
    fun `the lock widget reads its texts in the phone's language`() {
        val widget = LockWidget()
        set(widget, "appContext", onPhone("de-DE"))
        val textContext = LockWidget::class.java.getDeclaredMethod("getTextContext").also { it.isAccessible = true }.invoke(widget) as Context
        assertThat(LockWidgetRenderer.texts(textContext).now).isEqualTo(textContext.getString(R.string.kusi_lock_widget_now))
        assertThat(textContext.resources.configuration.locales[0].language).isEqualTo("de")
    }
}
