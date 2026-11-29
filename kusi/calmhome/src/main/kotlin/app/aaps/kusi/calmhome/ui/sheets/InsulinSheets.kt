package app.aaps.kusi.calmhome.ui.sheets

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.DialogsOnlyReason
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.InsulinLock
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import app.aaps.kusi.calmhome.ui.LocalCalmFormat
import app.aaps.kusi.calmhome.ui.lockShortText
import app.aaps.kusi.widget.WidgetLogic

/**
 * The Insulin menu (design 06a, without the quick amounts of step 6): **Calculator** first and largest, then **Any
 * amount**. Both open the stock AAPS dialog, which checks, constrains and confirms by itself; nothing is given here.
 * With "AAPS dialogs only" the reason is named under the title. A control this phone's role does not allow is not shown.
 */
@Composable
fun InsulinMenuSheet(
    state: CalmHomeState,
    onCalculator: (() -> Unit)?,
    onAnyAmount: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    val c = LocalCalmColors.current
    InWindowSheet(tag = SheetTags.INSULIN, spotText = stringResource(R.string.kusi_calm_sheet_insulin_spot), onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.kusi_calm_insulin), trailing = stringResource(R.string.kusi_calm_sheet_nothing_given))
        // C22: the reason in words, amber where it is a reason to check first (loop late, old glucose)
        (state.insulin as? InsulinAvailability.DialogsOnly)?.let { d ->
            val check = d.reason == DialogsOnlyReason.LOOP_LATE || d.reason == DialogsOnlyReason.GLUCOSE_OLD ||
                d.reason == DialogsOnlyReason.PUMP_NOT_REACHED || d.reason == DialogsOnlyReason.BG_QUALITY || d.reason == DialogsOnlyReason.BG_FROZEN
            Text(
                dialogsOnlyText(d.reason, state.loopAgeMin, state.capsule.pod?.patchPump ?: true), color = if (check) c.amber else c.text2, fontSize = 15.sp,
                fontWeight = if (check) FontWeight.SemiBold else null,
                modifier = Modifier.padding(bottom = 10.dp).testTag(SheetTags.INSULIN_REASON)
            )
        }
        ContextStrip(listOf(StripCells.glucose(state), StripCells.insulin(state), StripCells.carbs(state), StripCells.lastBolus(state)))
        Spacer(Modifier.height(12.dp))
        onCalculator?.let {
            // old glucose, or readings that look frozen (re-panel 1603): the calculator takes a fingerstick
            val reason = (state.insulin as? InsulinAvailability.DialogsOnly)?.reason
            val oldGlucose = reason == DialogsOnlyReason.GLUCOSE_OLD || reason == DialogsOnlyReason.BG_FROZEN
            SheetRow(
                icon = Icons.Filled.Calculate, iconTint = c.blue,
                title = stringResource(R.string.kusi_calm_sheet_calculator),
                sub = stringResource(if (oldGlucose) R.string.kusi_calm_sheet_calculator_sub_fingerstick else R.string.kusi_calm_sheet_calculator_sub),
                tag = SheetTags.CALCULATOR, onClick = it, large = true
            )
            Spacer(Modifier.height(10.dp))
        }
        onAnyAmount?.let {
            SheetRow(
                icon = Icons.Filled.Edit, iconTint = c.text2,
                title = stringResource(R.string.kusi_calm_sheet_any_amount),
                sub = stringResource(R.string.kusi_calm_sheet_any_amount_sub),
                tag = SheetTags.ANY_AMOUNT, onClick = it
            )
        }
    }
}

/** C22: the Insulin menu's reason line, without jargon */
@Composable
internal fun dialogsOnlyText(reason: DialogsOnlyReason, loopAgeMin: Long?, patchPump: Boolean = true): String = when (reason) {
    DialogsOnlyReason.CLIENT      -> stringResource(R.string.kusi_calm_dialogs_only_client)
    DialogsOnlyReason.PAUSED      -> stringResource(R.string.kusi_calm_dialogs_only_paused)
    DialogsOnlyReason.GLUCOSE_OLD -> stringResource(R.string.kusi_calm_dialogs_only_glucose_old)
    DialogsOnlyReason.LOOP_LATE   -> loopAgeMin?.let { stringResource(R.string.kusi_calm_dialogs_only_loop_late, it.toInt()) }
        ?: stringResource(R.string.kusi_calm_dialogs_only_loop_unknown)
    DialogsOnlyReason.PUMP_NOT_REACHED -> stringResource(if (patchPump) R.string.kusi_calm_dialogs_only_pod_not_reached else R.string.kusi_calm_dialogs_only_pump_not_reached)
    DialogsOnlyReason.BG_QUALITY  -> stringResource(R.string.kusi_calm_dialogs_only_bg_quality)
    DialogsOnlyReason.BG_FROZEN   -> stringResource(R.string.kusi_calm_dialogs_only_bg_frozen)
}

/**
 * A tap on the locked Insulin button: the full reason in a short sheet (design §4.6). Text only, no control: what
 * fixes the lock lives in the context row (Stop, Open pod, Record pen dose, Carbs eaten) or in Full AAPS.
 */
@Composable
fun InsulinLockSheet(state: CalmHomeState, reason: InsulinLock, onDismiss: () -> Unit) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val spot = stringResource(if (reason == InsulinLock.NOT_ALLOWED) R.string.kusi_calm_lock_spot_not_allowed else R.string.kusi_calm_lock_spot)
    InWindowSheet(tag = SheetTags.INSULIN_LOCK, infoOnly = true, spotText = spot, onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.kusi_calm_lock_title_insulin), leading = Icons.Filled.Lock, leadingTint = c.text2)
        Text(lockShortText(reason), color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(
            lockLongText(reason, f.glucose(WidgetLogic.LOW_MGDL, state.hero.mmol)), color = c.text2, fontSize = 16.sp, lineHeight = 22.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp)
        )
        ContextStrip(listOf(StripCells.glucose(state), StripCells.insulin(state), StripCells.carbs(state), StripCells.lastBolus(state)))
    }
}

@Composable
private fun lockLongText(reason: InsulinLock, lowText: String): String = when (reason) {
    InsulinLock.LOW            -> stringResource(R.string.kusi_calm_lock_long_low, lowText)
    InsulinLock.STARTING       -> stringResource(R.string.kusi_calm_lock_long_starting)
    InsulinLock.BOLUS_RUNNING  -> stringResource(R.string.kusi_calm_lock_long_bolus_running)
    InsulinLock.WAITING_FOR_POD -> stringResource(R.string.kusi_calm_lock_long_waiting_for_pod)
    InsulinLock.POD_FAULT      -> stringResource(R.string.kusi_calm_lock_long_pod_fault)
    InsulinLock.POD_SUSPENDED  -> stringResource(R.string.kusi_calm_lock_long_pod_suspended)
    InsulinLock.NO_POD         -> stringResource(R.string.kusi_calm_lock_long_no_pod)
    InsulinLock.PUMP_NOT_READY -> stringResource(R.string.kusi_calm_lock_long_pump_not_ready)
    InsulinLock.DISCONNECTED   -> stringResource(R.string.kusi_calm_lock_long_disconnected)
    InsulinLock.SUPER_BOLUS    -> stringResource(R.string.kusi_calm_lock_long_super_bolus)
    InsulinLock.CLOCK_CHANGE   -> stringResource(R.string.kusi_calm_lock_long_clock_change)
    InsulinLock.JUST_GIVEN     -> stringResource(R.string.kusi_calm_lock_long_just_given)
    InsulinLock.NOT_ALLOWED    -> stringResource(R.string.kusi_calm_lock_long_not_allowed)
    InsulinLock.OTHER          -> stringResource(R.string.kusi_calm_lock_long_other)
}
