package app.aaps.wear.complications

import android.app.Application
import android.content.Context
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceService.ComplicationRequestListener
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * KUSI: active complications. DataHandlerWear.triggerComplicationUpdates asks only the data sources that
 * [ActiveComplications] knows as bound. A data source is known only when it registers itself, which the
 * [ModernBaseComplicationProviderService] callbacks do. So every class of that list must inherit those callbacks
 * unchanged: a stock class added to the list that does not (another base class, or an override without the kusi
 * line, as CwfFaceComplication has) would silently never be refreshed by a sync again, only on its own update period
 * (the Watch Face Format ambient readouts were seen 4 minutes behind that way). Source scan of the stock list, as in
 * KusiWiringTest (the test runs with the module directory as working directory).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ActiveComplicationsWiringTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    private val base = ModernBaseComplicationProviderService::class.java

    @Before fun setUp() {
        context.getSharedPreferences("wear_active_complications", Context.MODE_PRIVATE).edit().clear().commit()
    }

    /** The classes of `modernComplications` in DataHandlerWear.triggerComplicationUpdates, resolved via its imports. */
    private fun refreshedClasses(): List<Class<*>> {
        val source = File("src/main/kotlin/app/aaps/wear/comm/DataHandlerWear.kt").absoluteFile.readText()
        val start = source.indexOf("val modernComplications = listOf(")
        assertThat(start).isAtLeast(0)
        val end = source.indexOf("\n        )", start)
        assertThat(end).isGreaterThan(start)
        val names = Regex("""(\w+)::class\.java""").findAll(source.substring(start, end)).map { it.groupValues[1] }.toList()
        return names.map { name ->
            val fqcn = Regex("""(?m)^import ([\w.]+\.$name)$""").find(source)?.groupValues?.get(1) ?: "${base.packageName}.$name"
            Class.forName(fqcn)
        }
    }

    @Test fun `the stock refresh list was found`() {
        // 23 data sources in 4.0.0; a much shorter list means the scan broke, not that the list shrank
        assertThat(refreshedClasses().size).isAtLeast(20)
    }

    @Test fun `every refreshed data source registers itself through the base class`() {
        val activated = base.getMethod("onComplicationActivated", Int::class.javaPrimitiveType, ComplicationType::class.java)
        val deactivated = base.getMethod("onComplicationDeactivated", Int::class.javaPrimitiveType)
        val request = base.getMethod("onComplicationRequest", ComplicationRequest::class.java, ComplicationRequestListener::class.java)
        refreshedClasses().forEach { cls ->
            assertWithMessage("${cls.simpleName} extends ModernBaseComplicationProviderService").that(base.isAssignableFrom(cls)).isTrue()
            for (m in listOf(activated, deactivated, request)) {
                val declaring = cls.getMethod(m.name, *m.parameterTypes).declaringClass
                assertWithMessage("${cls.simpleName}.${m.name} (an override must keep ActiveComplications)").that(declaring).isEqualTo(base)
            }
        }
    }

    @Test fun `activating and deactivating a data source changes what is refreshed`() {
        val all = refreshedClasses()
        assertThat(ActiveComplications.boundOnly(all, ActiveComplications.keys(context))).isEmpty()
        val sgv = Robolectric.buildService(SgvComplication::class.java).get()
        val battery = Robolectric.buildService(UploaderBatteryComplication::class.java).get()
        sgv.onComplicationActivated(3, ComplicationType.SHORT_TEXT)
        battery.onComplicationActivated(4, ComplicationType.RANGED_VALUE)
        assertThat(ActiveComplications.boundOnly(all, ActiveComplications.keys(context)))
            .containsExactly(SgvComplication::class.java, UploaderBatteryComplication::class.java)
        sgv.onComplicationDeactivated(3)
        assertThat(ActiveComplications.boundOnly(all, ActiveComplications.keys(context))).containsExactly(UploaderBatteryComplication::class.java)
        battery.onComplicationDeactivated(4)
        assertThat(ActiveComplications.boundOnly(all, ActiveComplications.keys(context))).isEmpty()
    }
}
