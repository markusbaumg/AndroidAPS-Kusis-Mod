package app.aaps.plugins.sync.wear.wearintegration.kusi

import app.aaps.core.data.model.BS
import app.aaps.core.data.model.GlucoseUnit
import app.aaps.core.data.pump.defs.PumpType
import app.aaps.core.interfaces.bolus.BatchAction
import app.aaps.core.interfaces.clientcontrol.ActionProgress
import app.aaps.core.interfaces.configuration.Config
import app.aaps.core.interfaces.constraints.ConstraintsChecker
import app.aaps.core.interfaces.db.PersistenceLayer
import app.aaps.core.interfaces.iob.GlucoseStatusProvider
import app.aaps.core.interfaces.iob.IobCobCalculator
import app.aaps.core.interfaces.logging.AAPSLogger
import app.aaps.core.interfaces.logging.LTag
import app.aaps.core.interfaces.plugin.ActivePlugin
import app.aaps.core.interfaces.profile.ProfileFunction
import app.aaps.core.interfaces.profile.ProfileUtil
import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.core.interfaces.rx.weardata.KusiConfirmInputs
import app.aaps.core.interfaces.utils.DateUtil
import app.aaps.core.interfaces.utils.TrendCalculator
import app.aaps.core.keys.UnitDoubleKey
import app.aaps.core.keys.interfaces.Preferences
import app.aaps.core.objects.constraints.ConstraintObject
import app.aaps.core.objects.extensions.round
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.ceil

/**
 * KUSI: watch confirm screen. Reads the display-only [KusiConfirmInputs] of a watch treatment confirm (port of the
 * 3.4.2.6 kusi `DataHandlerMobile.confirmDetails`, see KUSI_PATCHES.md, track wear2).
 *
 * DISPLAY ONLY: it reads current values and changes nothing. The confirm never needs it: a thrown failure gives null,
 * a non-finite value is dropped, and anything that would not encode gives null (see [encodable]); the watch then shows
 * the stock confirm screen. Nothing it returns is delivered or sent back; the watch's confirm sends
 * the stock returnCommand (the bolusId), and the master delivers only what it parked.
 *
 * - The plain profile ISF and IC are read (`getProfileIsfMgdl`, `getIc`), never `getIsfMgdl`, which would run
 *   AutoISF and write its cache (a loop input).
 * - A batch amount is capped with the same constraint calls as the master's `prepareBatch` (`capFixed`, and the
 *   negative-carbs clamp), so the estimate is made for the dose the master offers. The amount the watch shows as
 *   "what is delivered" stays the master's own confirmation lines.
 * - Null on an AAPSCLIENT: there the master caps and parks, and this phone's IOB, BG and constraints are not the
 *   master's.
 */
internal class KusiWearConfirm(
    private val aapsLogger: AAPSLogger,
    private val config: Config,
    private val dateUtil: DateUtil,
    private val profileFunction: ProfileFunction,
    private val profileUtil: ProfileUtil,
    private val preferences: Preferences,
    private val iobCobCalculator: IobCobCalculator,
    private val glucoseStatusProvider: GlucoseStatusProvider,
    private val trendCalculator: TrendCalculator,
    private val persistenceLayer: PersistenceLayer,
    private val constraintChecker: ConstraintsChecker,
    private val activePlugin: ActivePlugin,
) {

    /** The confirm's display-only values, or null (not a bolus / carbs / wizard confirm, on a client, or on any failure). */
    suspend fun inputs(progress: ActionProgress.Prepared, returnCommand: EventData, request: BatchAction.Bolus?): KusiConfirmInputs? = try {
        if (config.AAPSCLIENT) null
        else {
            val now = dateUtil.now()
            val offered = request?.let { offered(it) }
            treatment(returnCommand, progress.id, request, offered, progress.wizardDetail, now)?.let { measured(it, now) }?.let { encodable(it) }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        aapsLogger.error(LTag.WEAR, "Kusi confirm values not built", e)
        null
    }

    /** Insulin and carbs as the master's prepareBatch caps them (capFixed + clampNegativeCarbs). */
    private suspend fun offered(b: BatchAction.Bolus): Pair<Double, Int> {
        val insulin = constraintChecker.applyBolusConstraints(ConstraintObject(b.insulin, aapsLogger)).value()
        val carbs = constraintChecker.applyCarbsConstraints(ConstraintObject(b.carbs, aapsLogger)).value()
        return insulin to clampNegativeCarbs(carbs, b.carbsTimeOffsetMinutes) { orNull { iobCobCalculator.getCobInfo("KusiWearConfirm").displayCob } ?: 0.0 }
    }

    private suspend fun measured(t: KusiConfirmInputs, now: Long): KusiConfirmInputs {
        val units = orNull { profileFunction.getUnits() } ?: GlucoseUnit.MGDL
        val profile = orNull { profileFunction.getProfile() }
        // The newest reading, as the watch face, the overview and the loop's glucose status use it. ads.lastBg() is the
        // newest bucket of the fixed 5-minute grid and can be up to about 4.5 minutes older on a 1-minute CGM.
        val lastBg = orNull { iobCobCalculator.ads.getStatusDataCopy()?.firstOrNull() } ?: orNull { iobCobCalculator.ads.lastBg() }
        val glucoseStatus = orNull { glucoseStatusProvider.glucoseStatusData }
        val lastBolus = orNull { persistenceLayer.getNewestBolusOfType(BS.Type.NORMAL) }?.takeIf { it.isValid }
        val concentration = orNull { profile?.iCfg?.concentration }?.takeIf { it > 0.0 } ?: 1.0
        return t.copy(
            unitsMgdl = units == GlucoseUnit.MGDL,
            now = now,
            bgMgdl = lastBg?.recalculated,
            bgTimestamp = lastBg?.timestamp,
            // the delta belongs to the newest reading only
            deltaMgdl = glucoseStatus?.takeIf { lastBg != null && abs(it.date - lastBg.timestamp) < 60_000L }?.delta,
            arrow = orNull { trendCalculator.getTrendArrow(iobCobCalculator.ads)?.symbol } ?: "",
            lowMarkMgdl = orNull { profileUtil.convertToMgdl(preferences.get(UnitDoubleKey.OverviewLowMark), units) },
            // the profile ISF read directly: getIsfMgdl() would run AutoISF and write its cache (a loop input)
            isfMgdl = orNull { profile?.getProfileIsfMgdl() },
            ic = orNull { profile?.getIc() },
            iobNow = orNull {
                iobCobCalculator.calculateIobFromBolus().round().iob + iobCobCalculator.calculateIobFromTempBasalsIncludingConvertedExtended().round().basaliob
            },
            cobNow = orNull { iobCobCalculator.getCobInfo("KusiWearConfirm").displayCob },
            // the pump's speed is per pump unit; a concentrated insulin needs fewer of them
            secondsPerUnit = orNull { bolusSecondsPerUnit(activePlugin.activePump.pumpDescription.pumpType) }?.let { it / concentration },
            insulinPeakMin = orNull { profile?.iCfg?.peak },
            lastBolusAt = lastBolus?.timestamp,
            lastBolusAmount = lastBolus?.amount,
            maxBolus = t.maxBolus ?: orNull { constraintChecker.getMaxBolusAllowed().value() },
        )
    }

    /**
     * [k] with every value the wire can carry, or null. The phone sends the ConfirmAction as JSON with the default
     * `Json` (EventData.serialize), which throws on NaN and Infinity: one non-finite display value would cost the whole
     * confirm, the stock returnCommand and lines included. A non-finite value is therefore dropped ([finite]), and
     * whatever still does not encode gives null (the watch shows the stock screen).
     */
    private fun encodable(k: KusiConfirmInputs): KusiConfirmInputs? {
        val f = finite(k) ?: return null.also { aapsLogger.debug(LTag.WEAR, "Kusi confirm values dropped: non-finite amount") }
        return try {
            Json.encodeToString(KusiConfirmInputs.serializer(), f)
            f
        } catch (e: SerializationException) {
            aapsLogger.error(LTag.WEAR, "Kusi confirm values not encodable", e)
            null
        }
    }

    private inline fun <T> orNull(block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        aapsLogger.debug(LTag.WEAR, "Kusi confirm value unavailable: $e")
        null
    }

    companion object {

        /**
         * What is confirmed, from the stock prepare: kind, amounts and carb timing, bound to [bolusId]. [request] is the
         * batch bolus the phone asked the master for and [offered] its capped insulin and carbs; [wizardDetail] the
         * master's wizard result. Null for anything else (temp target, profile switch, running mode, scenes, ...), or
         * when [returnCommand] does not carry [bolusId].
         */
        fun treatment(
            returnCommand: EventData, bolusId: Long, request: BatchAction.Bolus?, offered: Pair<Double, Int>?, wizardDetail: EventData.WizardDetail?, now: Long
        ): KusiConfirmInputs? = when (returnCommand) {
            is EventData.ActionBolusConfirmed  -> if (request == null || offered == null || returnCommand.bolusId != bolusId) null else {
                val (insulin, carbs) = offered
                val eCarbs = request.eCarbsGrams.takeIf { it > 0 }
                KusiConfirmInputs(
                    bolusId = bolusId,
                    kind = if (insulin > 0.0) KusiConfirmInputs.KIND_BOLUS else KusiConfirmInputs.KIND_CARBS,
                    insulin = insulin, carbs = carbs, requestedInsulin = request.insulin, requestedCarbs = request.carbs,
                    label = request.notes, now = now,
                    carbsDelayMin = request.carbsTimeOffsetMinutes.takeIf { it > 0 }, carbsAlarm = request.alarm,
                    eCarbs = eCarbs, eCarbsDurationH = eCarbs?.let { request.eCarbsDurationHours }, eCarbsOffsetMin = eCarbs?.let { request.eCarbsDelayMinutes }
                )
            }

            is EventData.ActionECarbsConfirmed -> if (request == null || offered == null || returnCommand.bolusId != bolusId) null else KusiConfirmInputs(
                bolusId = bolusId, kind = KusiConfirmInputs.KIND_ECARBS,
                insulin = 0.0, carbs = offered.second, requestedCarbs = request.carbs, now = now,
                carbsStart = now + request.carbsTimeOffsetMinutes * 60_000L, carbsDurationH = request.carbsDurationHours
            )

            is EventData.ActionWizardConfirmed -> if (wizardDetail == null || returnCommand.timeStamp != bolusId) null else KusiConfirmInputs(
                bolusId = bolusId, kind = KusiConfirmInputs.KIND_WIZARD,
                // the dose the watch shows before its correction (AcceptActivity: unclampedInsulin + correction)
                insulin = wizardDetail.unclampedInsulin, carbs = wizardDetail.carbs, now = now,
                maxBolus = wizardDetail.maxBolus.takeIf { it > 0.0 },
                carbsDelayMin = wizardDetail.carbTimeMinutes.takeIf { it > 0 }, carbsAlarm = wizardDetail.alarm,
                eCarbs = wizardDetail.eCarbsGrams.takeIf { it > 0 },
                eCarbsDurationH = wizardDetail.eCarbsDurationHours.takeIf { wizardDetail.eCarbsGrams > 0 },
                eCarbsOffsetMin = wizardDetail.eCarbsDelayMinutes.takeIf { wizardDetail.eCarbsGrams > 0 }
            )

            else                               -> null
        }

        /**
         * [k] with each non-finite optional value set to null (its row stays out on the watch), or null when the amount
         * itself is not finite. Covers every Double of [KusiConfirmInputs]; KusiWearConfirmTest checks that by reflection.
         */
        fun finite(k: KusiConfirmInputs): KusiConfirmInputs? =
            if (!k.insulin.isFinite()) null
            else k.copy(
                requestedInsulin = k.requestedInsulin.finiteOrNull(),
                bgMgdl = k.bgMgdl.finiteOrNull(),
                deltaMgdl = k.deltaMgdl.finiteOrNull(),
                lowMarkMgdl = k.lowMarkMgdl.finiteOrNull(),
                isfMgdl = k.isfMgdl.finiteOrNull(),
                ic = k.ic.finiteOrNull(),
                iobNow = k.iobNow.finiteOrNull(),
                cobNow = k.cobNow.finiteOrNull(),
                secondsPerUnit = k.secondsPerUnit.finiteOrNull(),
                lastBolusAmount = k.lastBolusAmount.finiteOrNull(),
                maxBolus = k.maxBolus.finiteOrNull(),
            )

        private fun Double?.finiteOrNull(): Double? = this?.takeIf { it.isFinite() }

        /** The master's negative-carbs clamp (MasterActionExecutorImpl.clampNegativeCarbs): no future removal, at most the COB. */
        inline fun clampNegativeCarbs(carbs: Int, carbsTimeOffsetMinutes: Int, cob: () -> Double): Int {
            if (carbs >= 0) return carbs
            if (carbsTimeOffsetMinutes > 0) return 0
            val c = cob()
            return if (carbs < -c) ceil(-c).toInt() else carbs
        }

        /**
         * Approximate bolus delivery speed of [pumpType] in seconds per pump unit, display only. Omnipod Eros / DASH: one
         * 0.05 U pulse every 2 s; Medtronic: 1.5 U/min. Null for pumps whose speed is configurable or unknown here.
         */
        fun bolusSecondsPerUnit(pumpType: PumpType?): Double? = when (pumpType) {
            PumpType.OMNIPOD_EROS, PumpType.OMNIPOD_DASH -> 40.0
            null                                         -> null
            else                                         -> if (pumpType.name.startsWith("MEDTRONIC")) 40.0 else null
        }
    }
}
