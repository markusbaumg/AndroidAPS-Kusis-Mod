package app.aaps.kusi.calmhome.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import app.aaps.core.data.model.TT
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.PresetKind
import app.aaps.kusi.calmhome.model.RunningTt
import app.aaps.kusi.calmhome.model.TargetLock
import app.aaps.kusi.calmhome.model.TtPresetRow
import app.aaps.kusi.calmhome.model.TtSource

/** The words around a temp target (design 07, 07b), from the app's string resources */

/** "Eating soon", "Activity", "Hypo", else "Temp target" */
@Composable
@ReadOnlyComposable
fun ttReasonText(reason: TT.Reason): String = when (reason) {
    TT.Reason.EATING_SOON  -> stringResource(R.string.kusi_calm_tt_reason_eating_soon)
    TT.Reason.ACTIVITY     -> stringResource(R.string.kusi_calm_tt_reason_activity)
    TT.Reason.HYPOGLYCEMIA -> stringResource(R.string.kusi_calm_tt_reason_hypo)
    else                   -> stringResource(R.string.kusi_calm_tt_reason_other)
}

/** "set by you", "by automation", "from the watch", "scene Sport" */
@Composable
@ReadOnlyComposable
fun ttSourceText(source: TtSource, sceneName: String?): String = when (source) {
    TtSource.YOU        -> stringResource(R.string.kusi_calm_tt_by_you)
    TtSource.AUTOMATION -> stringResource(R.string.kusi_calm_tt_by_automation)
    TtSource.WATCH      -> stringResource(R.string.kusi_calm_tt_from_watch)
    TtSource.SCENE      -> sceneName?.let { stringResource(R.string.kusi_calm_tt_by_scene, it) } ?: stringResource(R.string.kusi_calm_tt_by_a_scene)
}

/** "Activity · set by you" */
@Composable
@ReadOnlyComposable
fun ttTitle(tt: RunningTt): String = stringResource(R.string.kusi_calm_tt_title, ttReasonText(tt.reason), ttSourceText(tt.source, tt.sceneName))

/** "7,8", or "7,0–8,0" for a range */
fun CalmFormat.ttValue(tt: RunningTt, mmol: Boolean): String =
    if (tt.isRange) "${glucose(tt.lowMgdl, mmol)}–${glucose(tt.highMgdl, mmol)}" else glucose(tt.targetMgdl, mmol)

/** "Until 15:44 · 1 h 12 min", or "No end set" */
@Composable
@ReadOnlyComposable
fun ttEndText(tt: RunningTt, now: Long, f: CalmFormat): String =
    tt.end?.let { stringResource(R.string.kusi_calm_tt_until, f.time(it), durationText(it - now)) } ?: stringResource(R.string.kusi_calm_tt_no_end)

/** "45 min", "1 h", "1 h 30 min"; a remaining time is rounded up to the next whole minute */
@Composable
@ReadOnlyComposable
fun durationText(ms: Long): String {
    val m = (ms.coerceAtLeast(0L) + 59_999L) / 60_000L
    return when {
        m < 60       -> stringResource(R.string.kusi_calm_ago_minutes, m.toInt())
        m % 60 == 0L -> stringResource(R.string.kusi_calm_ago_hours, (m / 60).toInt())
        else         -> stringResource(R.string.kusi_calm_ago_hours_minutes, (m / 60).toInt(), (m % 60).toInt())
    }
}

/** A preset's name: the owner's, or the fixed preset's, else its reason */
@Composable
@ReadOnlyComposable
fun presetName(p: TtPresetRow): String = p.name ?: ttReasonText(p.reason)

/** "Lower target 5,0 · 45 min", "Higher target after a low 8,9 · 1 h" */
@Composable
@ReadOnlyComposable
fun presetSub(p: TtPresetRow, mmol: Boolean, f: CalmFormat): String {
    val value = f.glucose(p.targetMgdl, mmol)
    val span = durationText(p.durationMs)
    return when (p.kind) {
        PresetKind.LOWER     -> stringResource(R.string.kusi_calm_tt_preset_lower, value, span)
        PresetKind.HIGHER    -> stringResource(R.string.kusi_calm_tt_preset_higher, value, span)
        PresetKind.AFTER_LOW -> stringResource(R.string.kusi_calm_tt_preset_after_low, value, span)
        PresetKind.SAME      -> stringResource(R.string.kusi_calm_tt_preset_same, value, span)
    }
}

/** On the locked Target button */
@Composable
@ReadOnlyComposable
fun targetLockShortText(reason: TargetLock): String = when (reason) {
    TargetLock.POD_FAULT     -> stringResource(R.string.kusi_calm_lock_pod_fault)
    TargetLock.POD_SUSPENDED -> stringResource(R.string.kusi_calm_lock_pod_suspended)
    TargetLock.NOT_ALLOWED   -> stringResource(R.string.kusi_calm_lock_not_allowed)
}
