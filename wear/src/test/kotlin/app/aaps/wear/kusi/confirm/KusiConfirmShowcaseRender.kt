package app.aaps.wear.kusi.confirm

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.os.Looper
import android.view.View
import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.rx.weardata.KusiConfirmInputs
import app.aaps.wear.comm.DataLayerListenerServiceWear
import app.aaps.wear.interaction.actions.AcceptActivity
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * README showcase (test source set only, never shipped): the watch confirm screen of a 0.50 U bolus with the synthetic
 * story of docs/kusi/showcase/README.md (B-confirm), drawn from the real AcceptActivity and KusiConfirmSections
 * into a 450 x 450 PNG with Robolectric's native graphics. Skipped unless WATCHFACE_RENDER_OUT is set; writes
 * `<out>/confirm/show_confirm_en.png`. The curved title (Wear Compose, Path.getPathIterator) needs java.nio opened to
 * Robolectric, so the test JVM needs JAVA_TOOL_OPTIONS=--add-opens=java.base/java.nio=ALL-UNNAMED (skipped without):
 *
 *   JAVA_TOOL_OPTIONS=--add-opens=java.base/java.nio=ALL-UNNAMED WATCHFACE_RENDER_OUT=/abs/out \
 *     ./gradlew :wear:testFullDebugUnitTest --tests '*KusiConfirmShowcaseRender*'
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "en-rUS-w225dp-h225dp-round-xhdpi")
class KusiConfirmShowcaseRender {

    private val outDir: File? = System.getenv("WATCHFACE_RENDER_OUT")?.takeIf { it.isNotBlank() }?.let { File(it) }

    @Test
    fun renderConfirm() {
        val out = outDir
        assumeTrue("set WATCHFACE_RENDER_OUT=<dir> to render", out != null)
        assumeTrue("the curved title needs JAVA_TOOL_OPTIONS=--add-opens=java.base/java.nio=ALL-UNNAMED", nioOpen())
        Locale.setDefault(Locale.US)
        val now = System.currentTimeMillis()
        // B-confirm: 0.50 U at S1 (6.4 →, +0.1, 1'), profile ISF 3.5 mmol/L (63.1 mg/dL), IC 10, IOB 1.25, COB 12 g, max bolus 2.0
        val inputs = KusiConfirmInputs(
            bolusId = 4711L, kind = KusiConfirmInputs.KIND_BOLUS, insulin = 0.5, carbs = 0, requestedInsulin = 0.5, requestedCarbs = 0,
            unitsMgdl = false, now = now, bgMgdl = 6.4 * 18.0, bgTimestamp = now - 60_000L, deltaMgdl = 0.1 * 18.0, arrow = "→",
            lowMarkMgdl = 70.0, isfMgdl = 63.1, ic = 10.0, iobNow = 1.25, cobNow = 12.0, maxBolus = 2.0
        )
        val intent = Intent(org.robolectric.RuntimeEnvironment.getApplication(), AcceptActivity::class.java).apply {
            putExtra(DataLayerListenerServiceWear.KEY_TITLE, "Treatment")
            putExtra(DataLayerListenerServiceWear.KEY_MESSAGE, "")
            putExtra(DataLayerListenerServiceWear.KEY_ACTION_DATA, EventData.ActionBolusConfirmed(4711L).serialize())
            putExtra(DataLayerListenerServiceWear.KEY_LINE_ROLES, arrayOf("BOLUS"))
            putExtra(DataLayerListenerServiceWear.KEY_LINE_TEXTS, arrayOf("Bolus: 0.50 U"))
            putExtra(KusiConfirm.KEY_INPUTS, KusiConfirm.encode(inputs))
        }
        val activity = Robolectric.buildActivity(AcceptActivity::class.java, intent).setup().get()
        repeat(10) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        val px = 450
        val root = activity.window.decorView
        root.measure(View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, px, px)
        shadowOf(Looper.getMainLooper()).idle()
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.BLACK)
        root.draw(canvas)
        // the round display: black outside the inscribed circle
        canvas.drawPath(Path().apply {
            addCircle(px / 2f, px / 2f, px / 2f, Path.Direction.CW)
            fillType = Path.FillType.INVERSE_WINDING
        }, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK })
        val dir = File(out!!, "confirm").apply { mkdirs() }
        FileOutputStream(File(dir, "show_confirm_en.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // something was drawn (text and card), not an empty black frame
        var lit = 0
        for (y in 0 until px) for (x in 0 until px) {
            val c = bmp.getPixel(x, y)
            if (maxOf(Color.red(c), Color.green(c), Color.blue(c)) > 60) lit++
        }
        assertTrue("confirm screen drew nothing ($lit lit px)", lit > 2_000)
    }

    /** java.nio opened to this (unnamed) module; by reflection, as the unit tests compile against android.jar (no Module). */
    private fun nioOpen(): Boolean = try {
        val getModule = Class::class.java.getMethod("getModule")
        val moduleClass = Class.forName("java.lang.Module")
        moduleClass.getMethod("isOpen", String::class.java, moduleClass)
            .invoke(getModule.invoke(java.nio.ByteBuffer::class.java), "java.nio", getModule.invoke(KusiConfirmShowcaseRender::class.java)) as Boolean
    } catch (_: ReflectiveOperationException) {
        true
    }
}
