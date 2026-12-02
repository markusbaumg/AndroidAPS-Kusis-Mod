package app.aaps.kusi.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.SeekBar
import android.widget.TextView
import app.aaps.kusi.widgets.R
import kotlin.math.roundToInt

/**
 * KUSI: phone widgets. The configuration screen of one [KusiWidget] (port of the 3.4 WidgetConfigureActivity changes):
 * glass tint slider with its percentage, dark glass, and the two quick-bolus amounts in steps of 0.05 U (the bolus
 * constraints are applied again at confirmation). Plain views and [KusiWidgetPrefs] only: nothing is injected.
 * KUSI HW10: in the phone's language, as the widget it sets up ([KusiWidgetLanguage]), not in the AAPS language.
 */
class KusiWidgetConfigureActivity : Activity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    /** KUSI HW10: the screen's texts and number formats in the phone's language, as the widget's */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(KusiWidgetLanguage.context(newBase))
    }

    public override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Backing out cancels the placement
        setResult(RESULT_CANCELED)
        appWidgetId = intent.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        setContentView(R.layout.kusi_widget_configure)
        val prefs = KusiWidgetPrefs(this)
        val id = appWidgetId

        val opacityValue = findViewById<TextView>(R.id.opacity_value)
        val seekBar = findViewById<SeekBar>(R.id.seekBar)
        seekBar.progress = prefs.opacity(id)
        opacityValue.text = getString(R.string.kusi_widget_percent, WidgetLogic.glassTintPercent(seekBar.progress))
        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onStopTrackingTouch(seekBar: SeekBar) {}
            override fun onStartTrackingTouch(seekBar: SeekBar) {}
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                opacityValue.text = getString(R.string.kusi_widget_percent, WidgetLogic.glassTintPercent(progress))
                if (!fromUser) return
                prefs.setOpacity(id, progress)
                KusiWidget.updateWidget(this@KusiWidgetConfigureActivity, "WidgetConfigure")
            }
        })

        val useBlack = findViewById<CheckBox>(R.id.useBlack)
        useBlack.isChecked = prefs.useBlack(id)
        useBlack.setOnCheckedChangeListener { _, value ->
            prefs.setUseBlack(id, value)
            KusiWidget.updateWidget(this, "WidgetConfigure")
        }

        // Quick-bolus amounts, per widget, in steps of 0.05 U (constraints are applied again at confirmation)
        findViewById<View>(R.id.bolus_settings).visibility = if (KusiWidgets.QUICK_BOLUS_ENABLED) View.VISIBLE else View.GONE
        val unit = getString(R.string.kusi_widget_unit_insulin)
        listOf(
            Triple(1, R.id.bolus1_seek, R.id.bolus1_value),
            Triple(2, R.id.bolus2_seek, R.id.bolus2_value)
        ).forEach { (slot, seekId, labelId) ->
            val seek = findViewById<SeekBar>(seekId)
            val label = findViewById<TextView>(labelId)
            seek.max = ((WidgetLogic.MAX_AMOUNT - WidgetLogic.MIN_AMOUNT) / AMOUNT_STEP).roundToInt()
            seek.progress = WidgetLogic.amountToProgress(prefs.bolusAmountCu(id, slot), AMOUNT_STEP)
            label.text = WidgetLogic.amountText(WidgetLogic.clampAmount(WidgetLogic.centiUnitsToUnits(prefs.bolusAmountCu(id, slot)))) + " " + unit
            seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onStopTrackingTouch(seekBar: SeekBar) {}
                override fun onStartTrackingTouch(seekBar: SeekBar) {}
                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    val amount = WidgetLogic.progressToAmount(progress, AMOUNT_STEP)
                    label.text = WidgetLogic.amountText(amount) + " " + unit
                    if (!fromUser) return
                    prefs.setBolusAmountCu(id, slot, WidgetLogic.unitsToCentiUnits(amount))
                    KusiWidget.updateWidget(this@KusiWidgetConfigureActivity, "WidgetConfigure")
                }
            })
        }

        findViewById<Button>(R.id.close).setOnClickListener {
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
            KusiWidget.updateWidget(this, "WidgetConfigure")
            finish()
        }
    }

    companion object {

        private const val AMOUNT_STEP = 0.05
    }
}
