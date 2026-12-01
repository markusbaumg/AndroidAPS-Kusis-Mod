package app.aaps.wear.kusi.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.rx.weardata.KusiConfirmInputs
import app.aaps.core.interfaces.rx.weardata.LoopStatusData
import app.aaps.core.interfaces.rx.weardata.OapsResultInfo
import app.aaps.core.interfaces.rx.weardata.TargetRange
import app.aaps.wear.WearApp
import app.aaps.wear.watchfaces.common.PhoneReachability
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

/**
 * KUSI: emulator test only (debug source set, never in a release variant).
 *
 * Builds the events the phone sends in one sync (Preferences, GraphData, TreatmentData, SingleBg, Status) from string
 * extras, runs each through the wire format (serialize → deserialize, as DataLayerListenerServiceWear.onMessageReceived
 * does) and posts it to the wear rxBus. `--es kind confirm|wizard` posts a ConfirmAction instead; `--es lang en` writes
 * its title and lines as the owner's phone does (AAPS language "en": "Treatment", "Bolus: 0.50 U", "Carbs: 30 g"),
 * `--es warn true` adds the master's constraint warning. `--es kind loopstatus` posts a LoopStatusResponse (for an open
 * Loop Status screen, mode from `loopMode`), `--es kind modes` the phone's running mode list (for the picker).
 */
class KusiDebugInjectReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as WearApp
        fun s(key: String, def: String) = intent.getStringExtra(key) ?: def
        fun d(key: String, def: Double) = intent.getStringExtra(key)?.toDoubleOrNull() ?: def
        fun l(key: String, def: Long) = intent.getStringExtra(key)?.toLongOrNull() ?: def
        fun post(e: EventData) {
            val wire = EventData.deserialize(e.serialize())
            Log.i(TAG, "post ${wire::class.simpleName}")
            app.rxBus.send(wire.also { it.sourceNodeId = "kusi-debug" })
        }

        // reach: "true" / "false" answer for the capability lookup of the faces, "real" = ask the data layer
        when (s("reach", "keep")) {
            "true"  -> PhoneReachability.offlineAnswer = true
            "false" -> PhoneReachability.offlineAnswer = false
            "real"  -> PhoneReachability.offlineAnswer = null
        }

        val now = System.currentTimeMillis()
        val comma = s("comma", "true") == "true"
        val mgdl = s("mgdl", "false") == "true"
        fun num(v: Double, decimals: Int) = String.format(Locale.ROOT, "%.${decimals}f", v).let { if (comma) it.replace('.', ',') else it }
        fun bgString(mg: Double) = if (mgdl) num(mg, 0) else num(mg / MMOL, 1)
        fun deltaString(mg: Double, detailed: Boolean) =
            (if (mg >= 0) "+" else "-") + if (mgdl) num(abs(mg), if (detailed) 1 else 0) else num(abs(mg) / MMOL, if (detailed) 2 else 1)

        when (s("kind", "data")) {
            "confirm", "wizard" -> {
                val wizard = s("kind", "") == "wizard"
                val id = now
                val insulin = d("insulin", 2.5)
                val carbs = l("carbs", if (wizard) 30 else 0).toInt()
                val bg = d("mmol", 7.1) * MMOL
                val inputs = KusiConfirmInputs(
                    bolusId = id, kind = if (wizard) KusiConfirmInputs.KIND_WIZARD else KusiConfirmInputs.KIND_BOLUS,
                    insulin = insulin, carbs = carbs, unitsMgdl = mgdl, now = now, bgMgdl = bg, bgTimestamp = now - 120_000L,
                    deltaMgdl = d("deltaMgdl", 2.0), arrow = arrow(s("arrow", "FLAT")), lowMarkMgdl = 70.0, isfMgdl = 45.0, ic = 13.0,
                    iobNow = d("iob", 1.25), cobNow = d("cobG", 12.0), secondsPerUnit = 40.0, insulinPeakMin = 55,
                    lastBolusAt = now - 25 * 60_000L, lastBolusAmount = 1.0, maxBolus = 10.0
                )
                // the IOB terms as AAPS 4's BolusWizard sends them: the positive active insulin (BolusWizard.kt:244-248)
                val wd = if (!wizard) null else EventData.WizardDetail(
                    totalInsulin = insulin, unclampedInsulin = insulin, carbs = carbs, insulinFromBG = 0.4, insulinFromTrend = 0.1,
                    insulinFromCOB = 0.0, insulinFromCarbs = carbs / 13.0, insulinFromBolusIOB = 0.3, insulinFromBasalIOB = 0.1,
                    includeBolusIOB = true, includeBasalIOB = true, percentageCorrection = 100, cob = 12.0, tempTargetLabel = null,
                    ic = 13.0, sens = 2.5, maxBolus = 10.0, bolusStep = 0.05
                )
                // as the master writes them (MasterActionExecutorImpl.buildFixedLines) in the phone's AAPS language
                val en = s("lang", "de") == "en"
                val lines = ArrayList<EventData.ConfirmActionLine>()
                lines += EventData.ConfirmActionLine("BOLUS", "Bolus: ${num(insulin, 2)} U")
                if (s("warn", "false") == "true")
                    lines += EventData.ConfirmActionLine(
                        "WARNING", (if (en) "Bolus constraint applied: %s U to %s U" else "Bolus Einschränkung angewendet: %s U bis %s U").format(num(insulin + 1.0, 2), num(insulin, 2))
                    )
                if (carbs > 0) lines += EventData.ConfirmActionLine("CARBS", if (en) "Carbs: $carbs g" else "Kohlenhydrate: $carbs g")
                val title = s("title", if (en) (if (wizard) "Bolus wizard" else "Treatment") else "Bestätigen")
                post(
                    EventData.ConfirmAction(
                        title = title, message = "", lines = lines, wizardDetail = wd, kusiConfirm = inputs,
                        returnCommand = if (wizard) EventData.ActionWizardConfirmed(id) else EventData.ActionBolusConfirmed(id)
                    )
                )
            }

            "loopstatus"        -> post(
                EventData.LoopStatusResponse(
                    now, LoopStatusData(
                        timestamp = now, loopMode = LoopStatusData.LoopMode.valueOf(s("loopMode", "LGS")), apsName = "AutoISF",
                        lastRun = now - 2 * MIN, lastEnact = now - 7 * MIN, tempTarget = null,
                        defaultRange = TargetRange(num(5.0, 1), num(6.5, 1), num(5.5, 1), "mmol"),
                        oapsResult = OapsResultInfo(changeRequested = false, isLetTempRun = true, rate = 0.85, ratePercent = 100, duration = 25, reason = "COB: 0, Dev: 0.3, BGI: -0.1")
                    )
                )
            )

            "modes"             -> {
                val m = EventData.RunningModeList.AvailableRunningMode.RunningMode.entries
                fun mode(name: String, durations: List<Int>? = null) = EventData.RunningModeList.AvailableRunningMode(m.first { it.name == name }, durations)
                post(
                    EventData.RunningModeList(
                        now, listOf(
                            mode("LOOP_CLOSED"), mode("LOOP_LGS"), mode("LOOP_OPEN"), mode("LOOP_DISABLE"),
                            mode("LOOP_USER_SUSPEND", listOf(60, 120, 180, 600)), mode("PUMP_DISCONNECT", listOf(15, 30, 60, 120, 180))
                        )
                    )
                )
            }

            else                -> {
                val sgv = d("mmol", 7.1) * MMOL
                val deltaMgdl = d("deltaMgdl", 0.0)
                val bgTime = now - l("bgAgeMin", 1) * MIN
                val low = d("lowMmol", 3.9) * MMOL
                val high = d("highMmol", 10.0) * MMOL
                fun single(time: Long, mg: Double, current: Boolean) = EventData.SingleBg(
                    dataset = 0, timeStamp = time, sgvString = bgString(mg), glucoseUnits = if (mgdl) "mg/dl" else "mmol",
                    slopeArrow = if (current) arrow(s("arrow", "FLAT")) else "--",
                    delta = deltaString(deltaMgdl, false), deltaDetailed = deltaString(deltaMgdl, true),
                    avgDelta = deltaString(deltaMgdl * 0.8, false), avgDeltaDetailed = deltaString(deltaMgdl * 0.8, true),
                    sgvLevel = if (mg > high) 1L else if (mg < low) -1L else 0L, sgv = mg, high = high, low = low, color = 0,
                    deltaMgdl = deltaMgdl, avgDeltaMgdl = deltaMgdl * 0.8
                )

                post(
                    EventData.Preferences(
                        timeStamp = now, wearControl = s("wearControl", "true") == "true", unitsMgdl = mgdl, bolusPercentage = 100, maxCarbs = 48,
                        maxBolus = 10.0, insulinButtonIncrement1 = 0.5, insulinButtonIncrement2 = 1.0, carbsButtonIncrement1 = 5, carbsButtonIncrement2 = 10
                    )
                )
                // 3 h of 5 min readings ending in the current one: the last delta going back, plus a slow wave
                val entries = ArrayList<EventData.SingleBg>()
                for (i in 36 downTo 1) {
                    val mg = (sgv - deltaMgdl * minOf(i, 6) + 22.0 * sin(i / 5.0) * minOf(i, 8) / 8.0).coerceIn(40.0, 400.0)
                    entries += single(bgTime - i * 5 * MIN, mg, false)
                }
                entries += single(bgTime, sgv, true)
                post(EventData.GraphData(entries))
                val predictions = ArrayList<EventData.SingleBg>()
                for (i in 1..18) predictions += EventData.SingleBg(
                    dataset = 0, timeStamp = bgTime + i * 5 * MIN, glucoseUnits = "mg/dl",
                    sgv = (sgv + deltaMgdl * minOf(i, 6) * 0.7 + (120.0 - sgv) * i / 30.0).coerceIn(40.0, 400.0), high = 0.0, low = 0.0, color = -0x1
                )
                post(
                    EventData.TreatmentData(
                        temps = arrayListOf(
                            EventData.TreatmentData.TempBasal(now - 90 * MIN, 0.85, now - 60 * MIN, 0.85, 1.4),
                            EventData.TreatmentData.TempBasal(now - 40 * MIN, 0.85, now - 10 * MIN, 0.85, 0.2)
                        ),
                        basals = arrayListOf(EventData.TreatmentData.Basal(now - 180 * MIN, now, 0.85)),
                        boluses = arrayListOf(
                            EventData.TreatmentData.Treatment(now - 120 * MIN, 3.5, 30.0, isSMB = false, isValid = true),
                            EventData.TreatmentData.Treatment(now - 70 * MIN, 0.4, 0.0, isSMB = true, isValid = true),
                            EventData.TreatmentData.Treatment(now - 35 * MIN, 0.25, 0.0, isSMB = true, isValid = true)
                        ),
                        predictions = predictions
                    )
                )
                post(single(bgTime, sgv, true))
                val loopAge = l("loopAgeMin", 2)
                val enactAge = l("enactAgeMin", -1)
                val iob = d("iob", 1.25)
                val ttMin = l("ttMin", 35)
                post(
                    EventData.Status(
                        dataset = 0, externalStatus = s("status", "").replace("\\n", "\n"),
                        iobSum = if (intent.hasExtra("iobText")) s("iobText", "") else num(iob, 2),
                        iobDetail = "(${num(iob * 0.7, 2)}|${num(iob * 0.3, 2)})",
                        cob = s("cob", "24g"), cobValue = d("cobG", 24.0), currentBasal = s("basal", if (comma) "0,35U/h" else "0.35U/h"),
                        battery = s("battery", "78"), rigBattery = "", openApsStatus = if (enactAge < 0) -1L else now - enactAge * MIN,
                        bgi = s("bgi", if (comma) "-0,3" else "-0.3"), batteryLevel = if ((s("battery", "78").toIntOrNull() ?: 0) >= 30) 1 else 0,
                        tempTarget = s("tt", if (comma) "6,5" else "6.5"), tempTargetLevel = l("ttLevel", 2).toInt(),
                        tempTargetDuration = if (ttMin < 0) -1L else ttMin * MIN,
                        reservoirString = s("reservoir", "112U"), reservoir = d("reservoirU", 112.0), reservoirLevel = l("resLevel", 0).toInt(),
                        loopMode = LoopStatusData.LoopMode.valueOf(s("loopMode", "CLOSED")),
                        lastLoopRunAt = if (loopAge < 0) 0L else now - loopAge * MIN
                    )
                )
            }
        }
    }

    private fun arrow(name: String): String = when (name) {
        "UP3", "DOWN3" -> "X"
        "UP2"          -> "⇈"
        "UP"           -> "↑"
        "UP45"         -> "↗"
        "FLAT"         -> "→"
        "DOWN45"       -> "↘"
        "DOWN"         -> "↓"
        "DOWN2"        -> "⇊"
        else           -> "??"
    }

    private companion object {

        const val TAG = "KusiDebugInject"
        const val MMOL = 18.0
        const val MIN = 60_000L
    }
}
