package app.aaps.kusi.calmhome.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.DialogsOnlyReason
import app.aaps.kusi.calmhome.model.InsulinAvailability
import app.aaps.kusi.calmhome.model.InsulinLock
import app.aaps.kusi.calmhome.model.LastBolus
import app.aaps.kusi.calmhome.model.TargetAvailability

/**
 * The fixed thumb zone geometry (design §4.1). The sheets use the same numbers, so that under the spot where the
 * Insulin and Target buttons are, a sheet shows only text (§4.1: the second tap of a double tap hits nothing).
 */
object ThumbMetrics {

    /** Insulin and Target: always this tall, they never move (redesign: 56 dp, the M3 Expressive medium button) */
    val BUTTON_HEIGHT = CalmSize.BUTTON

    /** The bottom row under the buttons (Full AAPS, the notes chip, pump activity, More): the old dock's place */
    val DOCK_HEIGHT = CalmSize.DOCK

    /** Space between the facts and the buttons (redesign: inside a zone, 16 dp) */
    val GAP_ABOVE_BUTTONS = CalmSize.IN_ZONE_GAP

    /** The bottom row's touch targets (Full AAPS, More, the notes chip): 48 dp, at the row's bottom */
    val DOCK_TARGET = CalmSize.TOUCH

    /**
     * The bottom row's drawn pair (Full AAPS, More) starts this far under Insulin and Target (owner, build 1608: "too
     * little margin to the elements above"; 6 dp in 1608). Review 1609: the 36 dp pills ended flush on the navigation
     * bar; the 32 dp pills ([CalmSize.PAIR_CHIP]) end 4 dp over the screen's bottom edge, no height taken from the middle
     * (every dp there is the Halo ring's on the S24 and the banner's text on the tightest frames)
     */
    val DOCK_CHIP_TOP = 12.dp

    /**
     * The drawn pills sit this far below the centre of their targets (4 dp: the targets fill the row, the pills
     * [DOCK_CHIP_TOP] under its top); the notes chip (32 dp) and the pump activity share the pair's centre line
     */
    val DOCK_DROP = DOCK_CHIP_TOP - (DOCK_HEIGHT - DOCK_TARGET) - (DOCK_TARGET - CalmSize.PAIR_CHIP) / 2

    /** The pills' centre line under the row's top */
    val DOCK_CHIP_CENTRE = DOCK_CHIP_TOP + CalmSize.PAIR_CHIP / 2

    /** Orbit: the sphere well under the icon, 28 dp, the glyph 16 dp in it */
    val SPHERE_WELL = 28.dp
    val SPHERE_GLYPH = 16.dp
}

/** KUSI: calm wizard: TalkBack's hold label for the tab the hold opens (build 1615: either tab), or the calculator */
internal fun holdLabelRes(tab: app.aaps.kusi.calmhome.model.wizard.WizardMode?): Int = when (tab) {
    app.aaps.kusi.calmhome.model.wizard.WizardMode.INSULIN -> R.string.kusi_calm_a11y_hold_insulin_direct
    app.aaps.kusi.calmhome.model.wizard.WizardMode.CARBS   -> R.string.kusi_calm_a11y_hold_carbs_direct
    null                                                   -> R.string.kusi_calm_a11y_hold_insulin
}

/**
 * The two big buttons, **Insulin** and **Target** (design §4.1, §4.6). On a client without a paired master both are
 * replaced by "Viewing only" (Full AAPS stays in the bottom row).
 *
 * Insulin: normal; "AAPS dialogs only" (no padlock); padlock with the reason; blue "1,00 U · 2 min ago" for 15 min after
 * a manual bolus. Target: normal; outlined purple "Change or end" while a TT runs; padlock "Pod fault" or "Delivery
 * suspended". The buttons only
 * report the tap; what it opens is decided by CalmHome / CalmActions.
 *
 * Redesign 29 Nov 2026 (SCALE_REVIEW §5.4): 56 dp, radius 16, outlined icon 20 dp in neutral grey (one accent in calm;
 * purple only while a TT runs), label 15 sp / 600, sub-line 11 sp / 500. D "Family": glass ([calmGlass]); a locked
 * button keeps the glass edge without the fill; a running TT stays the outlined purple button.
 */
@Composable
internal fun ThumbButtons(
    viewingOnly: Boolean,
    insulin: InsulinAvailability,
    justBolused: LastBolus?,
    now: Long,
    onInsulin: () -> Unit,
    target: TargetAvailability,
    onTarget: () -> Unit,
    modifier: Modifier = Modifier,
    /** step 4: hold Insulin → Calculator (a shortcut of Insulin → Calculator); null = no hold */
    onInsulinHold: (() -> Unit)? = null,
    /**
     * KUSI: calm wizard: the tab the hold opens the calm sheet on ("Insulin-Tab öffnen", build 1615 also
     * "Kohlenhydrate-Tab öffnen"); null = the hold opens the calculator ("Rechner öffnen")
     */
    insulinHoldTab: app.aaps.kusi.calmhome.model.wizard.WizardMode? = null,
    /** step 4: hold Target → the stock temp-target screen (Custom target…); null = no hold */
    onTargetHold: (() -> Unit)? = null,
    /** "Check pod first" or "Check pump first" (re-panel 1603) */
    patchPump: Boolean = true,
    /** the design's control slot ([CalmStyle.control]): shape and material; the geometry is shared ([ThumbMetrics]) */
    style: ControlStyle = CalmStyles.FAMILY.control
) {
    val c = LocalCalmColors.current
    if (viewingOnly || insulin == InsulinAvailability.ViewingOnly) {
        Row(
            modifier
                .fillMaxWidth()
                .height(ThumbMetrics.BUTTON_HEIGHT)
                .clip(RoundedCornerShape(style.radius))
                .border(1.dp, c.hair2, RoundedCornerShape(style.radius))
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Visibility, contentDescription = null, tint = c.text2, modifier = Modifier.size(CalmSize.BUTTON_ICON))
            Spacer(Modifier.width(12.dp))
            Column {
                FitText(stringResource(R.string.kusi_calm_viewing_only), c.text, CalmType.TITLE, fontWeight = FontWeight.SemiBold)
                // two lines that shrink together (line height in em) before they are cut, at a large font in German too
                Text(
                    stringResource(R.string.kusi_calm_viewing_only_sub), color = c.text2, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, lineHeight = 1.15.em,
                    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 11.sp, stepSize = 0.5.sp)
                )
            }
        }
        return
    }
    val f = LocalCalmFormat.current
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(CalmSize.BUTTON_GAP)) {
        // ---- Insulin
        val insulinTitle = stringResource(R.string.kusi_calm_insulin)
        when (insulin) {
            is InsulinAvailability.Locked -> {
                val reason = lockShortText(insulin.reason)
                ThumbButton(
                    icon = Icons.Outlined.Lock, iconTint = c.text3, title = insulinTitle, titleColor = c.text3,
                    sub = reason, subColor = c.text3, fill = null, edge = c.hair, glass = Glass.EDGE, style = style, tag = CalmTags.BTN_INSULIN,
                    a11y = stringResource(R.string.kusi_calm_a11y_locked, insulinTitle, reason), onClick = onInsulin,
                    // code review F6 (build 1615): a locked button's hold explains the lock, as its tap does
                    onHold = onInsulinHold, holdLabel = stringResource(R.string.kusi_calm_a11y_hold_lock)
                )
            }

            else                          -> {
                // C22: only "Insulin", "Locked · <reason>" or "1,00 U · 2 min ago"; the menu names a DialogsOnly reason.
                // Re-panel 1603 (§4.6): two reasons are named on the button too, in amber, because the top of the screen
                // can look normal meanwhile (fresh glucose, loop running): readings that look frozen and a pod not reached
                val check = (insulin as? InsulinAvailability.DialogsOnly)?.let { dialogsOnlyShortText(it.reason, patchPump) }
                val sub = justBolused?.let {
                    stringResource(R.string.kusi_calm_just_bolused, f.bolus(it.amount), ((now - it.at) / 60_000L).toInt().coerceAtLeast(1))
                } ?: check
                ThumbButton(
                    icon = Icons.Outlined.WaterDrop, iconTint = c.text2, title = insulinTitle, titleColor = c.text,
                    sub = sub, subColor = if (justBolused != null) c.blue else if (check != null) c.amber else c.text2, fill = c.surface, edge = null, glass = Glass.FULL, style = style,
                    tag = CalmTags.BTN_INSULIN, a11y = listOfNotNull(insulinTitle, sub).joinToString(", "), onClick = onInsulin,
                    onHold = onInsulinHold, holdLabel = stringResource(holdLabelRes(insulinHoldTab))
                )
            }
        }
        // ---- Target
        val targetTitle = stringResource(R.string.kusi_calm_target)
        when (target) {
            is TargetAvailability.Locked -> {
                val reason = targetLockShortText(target.reason)
                ThumbButton(
                    icon = Icons.Outlined.Lock, iconTint = c.text3, title = targetTitle, titleColor = c.text3,
                    sub = reason, subColor = c.text3, fill = null, edge = c.hair, glass = Glass.EDGE, style = style, tag = CalmTags.BTN_TARGET,
                    a11y = stringResource(R.string.kusi_calm_a11y_locked, targetTitle, reason), onClick = onTarget,
                    onHold = onTargetHold, holdLabel = stringResource(R.string.kusi_calm_a11y_hold_target)
                )
            }

            TargetAvailability.Running   -> {
                val sub = stringResource(R.string.kusi_calm_target_change_or_end)
                ThumbButton(
                    icon = Icons.Outlined.TrackChanges, iconTint = c.purple, title = targetTitle, titleColor = c.text,
                    sub = sub, subColor = c.text2, fill = c.purple.copy(alpha = 0.10f), edge = c.purple, style = style, tag = CalmTags.BTN_TARGET,
                    a11y = "$targetTitle, $sub", onClick = onTarget,
                    onHold = onTargetHold, holdLabel = stringResource(R.string.kusi_calm_a11y_hold_target)
                )
            }

            TargetAvailability.Normal,
            TargetAvailability.ViewingOnly -> ThumbButton(
                icon = Icons.Outlined.TrackChanges, iconTint = c.text2, title = targetTitle, titleColor = c.text,
                sub = null, subColor = c.text2, fill = c.surface, edge = null, glass = Glass.FULL, style = style, tag = CalmTags.BTN_TARGET,
                a11y = targetTitle, onClick = onTarget,
                onHold = onTargetHold, holdLabel = stringResource(R.string.kusi_calm_a11y_hold_target)
            )
        }
    }
}

@Composable
private fun RowScope.ThumbButton(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    titleColor: Color,
    sub: String?,
    subColor: Color,
    fill: Color?,
    edge: Color?,
    tag: String,
    /** redesign (D): the glass material in a dark palette; the light palette keeps [fill] and [edge] */
    glass: Glass = Glass.NONE,
    /** the design's control slot: shape and material */
    style: ControlStyle,
    a11y: String,
    onClick: () -> Unit,
    onHold: (() -> Unit)? = null,
    holdLabel: String? = null
) {
    val shape = RoundedCornerShape(style.radius)
    val c = LocalCalmColors.current
    Row(
        Modifier
            .weight(1f)
            .height(ThumbMetrics.BUTTON_HEIGHT)
            .clip(shape)
            .then(
                when {
                    // Family's glass needs the palette's glass (none in the light palette); the designs' own materials
                    // (Halo's solid, Glass's frost, Orbit's outline) are drawn in every palette
                    glass != Glass.NONE && (c.glass != null || style.material != ControlMaterial.GLASS) -> Modifier.calmControl(style, c, fill = glass == Glass.FULL)
                    else                                   -> Modifier
                        .then(if (fill != null) Modifier.background(fill) else Modifier)
                        .then(if (edge != null) Modifier.border(1.dp, edge, shape) else Modifier)
                }
            )
            .combinedClickable(onClick = onClick, onLongClick = onHold, onLongClickLabel = holdLabel.takeIf { onHold != null })
            .semantics(mergeDescendants = true) { role = Role.Button; contentDescription = a11y }
            .testTag(tag)
            .padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        // Orbit: the icon in the watch's sphere well (not on a locked button: the padlock alone)
        if (style.iconWell == IconWell.SPHERE && glass == Glass.FULL) Box(
            Modifier.size(ThumbMetrics.SPHERE_WELL).drawBehind { drawSphereWell(c, center, ThumbMetrics.SPHERE_WELL) },
            contentAlignment = Alignment.Center
        ) { Icon(icon, contentDescription = null, tint = OrbitInk.sphereGlyph(c), modifier = Modifier.size(ThumbMetrics.SPHERE_GLYPH)) }
        else Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(CalmSize.BUTTON_ICON))
        Spacer(Modifier.width(8.dp))
        // shrinks before it is cut at a large font size (step 5); title and sub-line together (facts compact)
        TitleSub(title, titleColor, sub, subColor, style.labelWeight, Modifier.weight(1f, fill = false))
    }
}

/**
 * The button label's fit (facts compact, FINAL_SPEC §2.3, found by P): the title and the sub-line shrink together, by
 * one factor in [STEP]s down to [MIN_SCALE], so "Ziel / Ändern, beenden" is never cut (it was in Orbit, German, font
 * 1,3) and the two lines never differ in step. Pure: [widthAt] gives the wider line's width at a factor.
 */
internal object ButtonLabelFit {

    const val MIN_SCALE = 0.7f
    const val STEP = 0.025f

    fun scale(avail: Int, widthAt: (Float) -> Int): Float {
        var k = 1f
        while (k > MIN_SCALE + 0.0001f && widthAt(k) > avail) k -= STEP
        return k.coerceAtLeast(MIN_SCALE)
    }
}

/** A button's title (15 sp) and sub-line (11 sp), one line each, shrunk together ([ButtonLabelFit]) */
@Composable
internal fun TitleSub(title: String, titleColor: Color, sub: String?, subColor: Color, weight: FontWeight, modifier: Modifier = Modifier) {
    val tm = rememberTextMeasurer()
    val base = LocalTextStyle.current
    val d = LocalDensity.current
    fun titleStyle(k: Float) = base.merge(TextStyle(fontSize = CalmType.TITLE * k, lineHeight = (CalmType.TITLE.value * 1.15f * k).sp, fontWeight = weight))
    fun subStyle(k: Float) = base.merge(TextStyle(fontSize = CalmType.CAPTION * k, lineHeight = (CalmType.CAPTION.value * 1.15f * k).sp, fontWeight = FontWeight.Medium))
    BoxWithConstraints(modifier) {
        val avail = constraints.maxWidth
        val k = remember(title, sub, avail, base, d, weight) {
            ButtonLabelFit.scale(avail) { k ->
                maxOf(
                    tm.measure(title, titleStyle(k), maxLines = 1, softWrap = false, density = d).size.width,
                    sub?.let { tm.measure(it, subStyle(k), maxLines = 1, softWrap = false, density = d).size.width } ?: 0
                )
            }
        }
        Column {
            Text(title, color = titleColor, style = titleStyle(k), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, color = subColor, style = subStyle(k), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** How a thumb button wears the glass (redesign, D): fill + edge + highlight, edge + highlight only (locked), or none */
internal enum class Glass { FULL, EDGE, NONE }

/**
 * Re-panel 1603: the "AAPS dialogs only" reasons named on the Insulin button ("Fingerstick first", "Check pod first");
 * null = the menu names it (C22). No padlock: the AAPS dialogs stay open (§4.6).
 */
@Composable
fun dialogsOnlyShortText(reason: DialogsOnlyReason, patchPump: Boolean): String? = when (reason) {
    DialogsOnlyReason.BG_FROZEN        -> stringResource(R.string.kusi_calm_dialogs_only_short_frozen)
    DialogsOnlyReason.PUMP_NOT_REACHED -> stringResource(if (patchPump) R.string.kusi_calm_dialogs_only_short_pod else R.string.kusi_calm_dialogs_only_short_pump)
    DialogsOnlyReason.CLIENT, DialogsOnlyReason.PAUSED, DialogsOnlyReason.GLUCOSE_OLD, DialogsOnlyReason.LOOP_LATE, DialogsOnlyReason.BG_QUALITY -> null
}

/**
 * "Pod fault", "Bolus running", … on the button (the short form; the lock sheet gives the full reason). No "Locked ·
 * low": in a low the button keeps its normal label (owner, 30 Nov 2026)
 */
@Composable
fun lockShortText(reason: InsulinLock): String = when (reason) {
    InsulinLock.STARTING       -> stringResource(R.string.kusi_calm_lock_starting)
    InsulinLock.BOLUS_RUNNING  -> stringResource(R.string.kusi_calm_lock_bolus_running)
    InsulinLock.WAITING_FOR_POD -> stringResource(R.string.kusi_calm_lock_waiting_for_pod)
    InsulinLock.POD_FAULT      -> stringResource(R.string.kusi_calm_lock_pod_fault)
    InsulinLock.POD_SUSPENDED  -> stringResource(R.string.kusi_calm_lock_pod_suspended)
    InsulinLock.NO_POD         -> stringResource(R.string.kusi_calm_lock_no_pod)
    InsulinLock.PUMP_NOT_READY -> stringResource(R.string.kusi_calm_lock_pump_not_ready)
    InsulinLock.DISCONNECTED   -> stringResource(R.string.kusi_calm_lock_disconnected)
    InsulinLock.SUPER_BOLUS    -> stringResource(R.string.kusi_calm_lock_super_bolus)
    InsulinLock.CLOCK_CHANGE   -> stringResource(R.string.kusi_calm_lock_clock_change)
    InsulinLock.JUST_GIVEN     -> stringResource(R.string.kusi_calm_lock_just_given)
    InsulinLock.NOT_ALLOWED    -> stringResource(R.string.kusi_calm_lock_not_allowed)
    InsulinLock.OTHER          -> stringResource(R.string.kusi_calm_lock_other)
}
