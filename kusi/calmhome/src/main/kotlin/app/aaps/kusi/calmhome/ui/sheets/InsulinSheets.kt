package app.aaps.kusi.calmhome.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.DialogsOnlyReason
import app.aaps.kusi.calmhome.model.GlucoseRange
import app.aaps.kusi.calmhome.model.Hero
import app.aaps.kusi.calmhome.model.HeroKind
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.InsulinLock
import app.aaps.kusi.calmhome.model.Tone
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import app.aaps.kusi.calmhome.ui.LocalCalmFormat
import app.aaps.kusi.calmhome.ui.lockShortText
import app.aaps.kusi.calmhome.ui.spokenTrend

/**
 * The Insulin menu (design 06a, without the quick amounts of step 6): **Calculator** first and largest, then **Any
 * amount**. Both open the stock AAPS dialog, which checks, constrains and confirms by itself; nothing is given here.
 * With "AAPS dialogs only" the reason is named under the title. A control this phone's role does not allow is not shown.
 *
 * Owner, 30 Nov 2026 ("do not lock the insulin button when you're low"): in LOW and URGENT LOW (also a stale low) the
 * menu opens as in the normal state, with a non-blocking warning at the top ([LowWarning]). It reads the hero, never
 * the context row, so it also shows while the LOW row is hidden on the home screen.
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
        LowWarning(state.hero, state.meta.lastReadingAt)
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

/** The hero says LOW or URGENT LOW, fresh or as the last reading (a stale low): the Insulin menu's warning shows */
internal fun lowWarningShown(hero: Hero): Boolean = hero.range == GlucoseRange.LOW || hero.range == GlucoseRange.URGENT_LOW

/**
 * Owner, 30 Nov 2026: the Insulin menu's warning in a low, non-blocking (FINAL_SPEC §10.5): "Glucose is low: 3,6 and
 * falling." and, on a fresh low, "The calculator counts it. Any amount does not." (the stock wizard uses the BG
 * correction, the insulin dialog does not). A stale low says "Last reading was low: 3,6 at 14:12." Read once by TalkBack
 * when the menu opens (polite live region). Nothing is locked or changed: it only says it.
 */
@Composable
private fun LowWarning(hero: Hero, lastReadingAt: Long?) {
    if (!lowWarningShown(hero)) return
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val value = hero.glucoseMgdl?.let { f.glucose(it, hero.mmol) } ?: return
    val fresh = hero.kind != HeroKind.STALE && hero.kind != HeroKind.NO_DATA
    val trend = if (fresh && !hero.arrowGrey) spokenTrend(hero.arrow) else null
    val urgent = hero.range == GlucoseRange.URGENT_LOW
    val title = when {
        !fresh                  -> lastReadingAt?.let { stringResource(R.string.kusi_calm_insulin_last_low_title, value, f.time(it)) }
            ?: stringResource(R.string.kusi_calm_insulin_low_title, value)
        urgent && trend != null -> stringResource(R.string.kusi_calm_insulin_very_low_title_trend, value, trend)
        urgent                  -> stringResource(R.string.kusi_calm_insulin_very_low_title, value)
        trend != null           -> stringResource(R.string.kusi_calm_insulin_low_title_trend, value, trend)
        else                    -> stringResource(R.string.kusi_calm_insulin_low_title, value)
    }
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .background(c.soft(Tone.RED), shape)
            .border(1.5.dp, c.red, shape)
            .padding(12.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .testTag(SheetTags.INSULIN_LOW_WARNING),
        verticalAlignment = Alignment.Top
    ) {
        Icon(Icons.AutoMirrored.Filled.TrendingDown, contentDescription = null, tint = c.red, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, color = c.text, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
            if (fresh) Text(stringResource(R.string.kusi_calm_insulin_low_body), color = c.text, fontSize = 13.sp, lineHeight = 18.sp)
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
    val spot = stringResource(if (reason == InsulinLock.NOT_ALLOWED) R.string.kusi_calm_lock_spot_not_allowed else R.string.kusi_calm_lock_spot)
    InWindowSheet(tag = SheetTags.INSULIN_LOCK, infoOnly = true, spotText = spot, onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.kusi_calm_lock_title_insulin), leading = Icons.Filled.Lock, leadingTint = c.text2)
        Text(lockShortText(reason), color = c.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(
            lockLongText(reason), color = c.text2, fontSize = 16.sp, lineHeight = 22.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp)
        )
        ContextStrip(listOf(StripCells.glucose(state), StripCells.insulin(state), StripCells.carbs(state), StripCells.lastBolus(state)))
    }
}

@Composable
private fun lockLongText(reason: InsulinLock): String = when (reason) {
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
