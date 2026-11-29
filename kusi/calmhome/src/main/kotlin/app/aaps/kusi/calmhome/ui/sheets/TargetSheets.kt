package app.aaps.kusi.calmhome.ui.sheets

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaps.core.data.model.TT
import app.aaps.core.ui.compose.icons.IcTtActivity
import app.aaps.core.ui.compose.icons.IcTtEatingSoon
import app.aaps.core.ui.compose.icons.IcTtHypo
import app.aaps.core.ui.compose.icons.IcTtManual
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.TargetLock
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import app.aaps.kusi.calmhome.ui.LocalCalmFormat
import app.aaps.kusi.calmhome.ui.presetName
import app.aaps.kusi.calmhome.ui.presetSub
import app.aaps.kusi.calmhome.ui.targetLockShortText

/**
 * The Target sheet (design 07): the owner's AAPS temp-target presets in the stored order, then "Custom target…". A
 * preset tap only hands its id to the stock quick-launch path ([onPreset] → `QuickLaunchAction.TempTargetPreset`),
 * which asks the one stock confirm; nothing changes before that. "Custom target…" opens the stock temp-target screen.
 * A control this phone's role does not allow is not shown.
 */
@Composable
fun TargetSheet(
    state: CalmHomeState,
    onPreset: ((String) -> Unit)?,
    onCustom: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val mmol = state.hero.mmol
    InWindowSheet(tag = SheetTags.TARGET, spotText = stringResource(R.string.kusi_calm_tt_spot), onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.kusi_calm_tt_sheet_title), leading = IcTtManual, leadingTint = c.purple)
        ContextStrip(listOf(StripCells.glucose(state), StripCells.insulin(state), StripCells.carbs(state), StripCells.targetNow(state)))
        Spacer(Modifier.height(12.dp))
        if (onPreset != null) {
            if (state.target.presets.isEmpty())
                Text(stringResource(R.string.kusi_calm_tt_no_presets), color = c.text2, fontSize = 15.sp, modifier = Modifier.padding(bottom = 10.dp))
            // C07: in a low, a preset that lowers the target is locked; a tap shows why and sends nothing
            var lockedTapped by remember { mutableStateOf(false) }
            state.target.presets.forEach { p ->
                if (p.locked) SheetRow(
                    icon = Icons.Filled.Lock, iconTint = c.text3,
                    title = presetName(p), sub = stringResource(R.string.kusi_calm_tt_locked_low),
                    tag = SheetTags.ttPreset(p.id), onClick = { lockedTapped = true }, dimmed = true
                )
                else SheetRow(
                    icon = ttIcon(p.reason), iconTint = c.purple,
                    title = presetName(p), sub = presetSub(p, mmol, f),
                    tag = SheetTags.ttPreset(p.id), onClick = { onPreset(p.id) }
                )
                Spacer(Modifier.height(8.dp))
            }
            if (lockedTapped) Text(
                stringResource(R.string.kusi_calm_tt_locked_low_reason), color = c.text, fontSize = 15.sp, lineHeight = 21.sp,
                modifier = Modifier.padding(bottom = 10.dp).testTag(SheetTags.TT_LOCKED_REASON)
            )
        }
        onCustom?.let {
            SheetRow(
                icon = Icons.Filled.Tune, iconTint = c.text2,
                title = stringResource(R.string.kusi_calm_tt_custom), sub = stringResource(R.string.kusi_calm_tt_custom_sub),
                tag = SheetTags.TT_CUSTOM, onClick = it
            )
        }
    }
}

/** The stock AAPS temp-target icons, by reason */
fun ttIcon(reason: TT.Reason): ImageVector = when (reason) {
    TT.Reason.EATING_SOON  -> IcTtEatingSoon
    TT.Reason.ACTIVITY     -> IcTtActivity
    TT.Reason.HYPOGLYCEMIA -> IcTtHypo
    else                   -> IcTtManual
}

/** A tap on the locked Target button: the reason, text only (design §4.6, as for Insulin) */
@Composable
fun TargetLockSheet(state: CalmHomeState, reason: TargetLock, onDismiss: () -> Unit) {
    val c = LocalCalmColors.current
    val spot = stringResource(if (reason == TargetLock.NOT_ALLOWED) R.string.kusi_calm_lock_spot_target_not_allowed else R.string.kusi_calm_lock_spot_target)
    InWindowSheet(tag = SheetTags.TARGET_LOCK, infoOnly = true, spotText = spot, onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.kusi_calm_lock_title_target), leading = Icons.Filled.Lock, leadingTint = c.text2)
        Text(targetLockShortText(reason), color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(
                when (reason) {
                    TargetLock.POD_FAULT     -> R.string.kusi_calm_lock_long_target_pod_fault
                    TargetLock.POD_SUSPENDED -> R.string.kusi_calm_lock_long_target_pod_suspended
                    TargetLock.NOT_ALLOWED   -> R.string.kusi_calm_lock_long_target_not_allowed
                }
            ),
            color = c.text2, fontSize = 16.sp, lineHeight = 22.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp)
        )
        ContextStrip(listOf(StripCells.glucose(state), StripCells.insulin(state), StripCells.carbs(state), StripCells.targetNow(state)))
    }
}
