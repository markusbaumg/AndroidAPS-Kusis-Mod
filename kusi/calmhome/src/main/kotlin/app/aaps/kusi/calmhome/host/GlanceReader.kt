package app.aaps.kusi.calmhome.host

import app.aaps.core.interfaces.aps.Loop
import app.aaps.core.interfaces.aps.RT
import app.aaps.kusi.calmhome.model.AutoIsfParts
import app.aaps.kusi.calmhome.model.Glance

/**
 * The Glance sheet's values (design §6 row 14), read from the last loop run as AAPS stored it: the request's raw
 * result (RT: eventual BG, target, the ISF it used, the AutoISF factors, the autosens ratio, IOB) and what the run asked
 * for after the constraints (`constraintsProcessed`). Nothing is recomputed, nothing is written.
 */
internal object GlanceReader {

    fun of(run: Loop.LastRun): Glance {
        val req = run.request ?: return Glance(runAt = run.lastAPSRun)
        val rt = req.rawData() as? RT
        val done = run.constraintsProcessed
        val tbr = done?.takeIf { it.isTempBasalRequested }
        return Glance(
            runAt = run.lastAPSRun,
            eventualMgdl = rt?.eventualBG,
            targetMgdl = rt?.targetBG ?: req.targetBG.takeIf { it > 0.0 },
            isfMgdl = rt?.variable_sens ?: req.variableSens,
            autoIsf = rt?.autoIsf?.let { AutoIsfParts(it.finalIsf, it.acceIsf, it.bgIsf, it.ppIsf, it.duraIsf, it.smbOn, it.smbOffReason) },
            autosensRatio = rt?.sensitivityRatio ?: req.autosensResult?.ratio,
            iobU = req.iob?.iob,
            tbrRate = tbr?.takeIf { !it.usePercent }?.rate,
            tbrPercent = tbr?.takeIf { it.usePercent }?.percent,
            tbrMinutes = tbr?.duration,
            smbU = done?.smb?.takeIf { it > 0.0 },
            carbsReq = (done?.carbsReq ?: req.carbsReq).takeIf { it > 0 }
        )
    }
}
