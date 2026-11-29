package app.aaps.kusi.calmhome.ui.sheets

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaps.core.data.configuration.Constants
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.CalmHomeState
import app.aaps.kusi.calmhome.model.CurveMark
import app.aaps.kusi.calmhome.model.Glance
import app.aaps.kusi.calmhome.model.LoopWords
import app.aaps.kusi.calmhome.ui.FitText
import app.aaps.kusi.calmhome.ui.LocalCalmColors
import app.aaps.kusi.calmhome.ui.LocalCalmFormat
import app.aaps.kusi.calmhome.ui.ageText
import app.aaps.kusi.widget.WidgetLogic

/**
 * Glance (design §6 row 14, step 4, ship round C33): what the **last loop run** saw and asked for, read from
 * `Loop.lastRun` as AAPS stored it ([Glance]); nothing is recomputed or multiplied here. Text only, no control.
 *
 * - Redesign: the 5-minute delta of the reading ("Glucose change +0,1 in 5 min"), moved here from under the number.
 * - Header "From the loop run at 14:31 · 1 min ago"; from [LoopWords.AMBER_MIN] (6) min the header is amber, the
 *   values grey and "may be outdated"; from [LoopWords.RED_MIN] (15) min the eventual BG and what the run asked for are
 *   hidden, with "Loop not running".
 * - "AAPS eventual BG (estimate)" in text2, never in range colours.
 * - The ISF exactly as reported, with the AutoISF factor ("2,4 mmol/L per U · AutoISF ×1,15"), and the profile ISF on
 *   its own line.
 * - The newest three SMBs ("14:28 · 0,40 U").
 */
@Composable
fun GlanceSheet(state: CalmHomeState, glance: Glance?, onDismiss: () -> Unit, recentSmbs: List<CurveMark> = emptyList()) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val mmol = state.hero.mmol
    InWindowSheet(tag = SheetTags.GLANCE, infoOnly = true, spotText = stringResource(R.string.kusi_calm_glance_spot), onDismiss = onDismiss) {
        SheetHeader(stringResource(R.string.kusi_calm_glance_title))
        // the glucose now, with its state word, as on every sheet (§7); the run's values follow
        ContextStrip(listOf(StripCells.glucose(state), StripCells.insulin(state), StripCells.carbs(state), StripCells.lastBolus(state)))
        Spacer(Modifier.height(12.dp))
        // redesign (BRIEF §3 #5): the delta left the home screen for this tap: "+0,1 in 5 min", AAPS's own number of
        // this reading, fresh only (none while stale, missing or frozen: the mapper's Meta.deltaMgdl)
        state.meta.deltaMgdl?.let { d ->
            GlanceRow(stringResource(R.string.kusi_calm_glance_delta), stringResource(R.string.kusi_calm_delta, f.delta(d, mmol)), null, SheetTags.GLANCE_DELTA)
            Spacer(Modifier.height(4.dp))
        }
        if (glance == null) {
            Text(
                stringResource(R.string.kusi_calm_more_last_run_none), color = c.text2, fontSize = 17.sp,
                modifier = Modifier.padding(bottom = 16.dp).testTag(SheetTags.GLANCE_NONE)
            )
            return@InWindowSheet
        }
        val age = ((state.now - glance.runAt).coerceAtLeast(0L)) / 60_000L
        val outdated = age >= LoopWords.AMBER_MIN
        val notRunning = age >= LoopWords.RED_MIN
        val valueColor = if (outdated) c.text3 else c.text
        Text(
            stringResource(R.string.kusi_calm_glance_from_run, f.time(glance.runAt), ageText(glance.runAt, state.now, f)),
            // SF11: the one 6 / 15 min rule: amber from 6, red from 15, as in the capsule
            color = when {
                notRunning -> c.red
                outdated   -> c.amber
                else       -> c.text2
            },
            fontSize = 15.sp, fontWeight = if (outdated) FontWeight.SemiBold else null,
            modifier = Modifier.testTag(SheetTags.GLANCE_HEADER)
        )
        if (outdated) Text(
            stringResource(if (notRunning) R.string.kusi_calm_glance_loop_not_running else R.string.kusi_calm_glance_may_be_outdated),
            color = if (notRunning) c.red else c.amber, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag(SheetTags.GLANCE_OUTDATED)
        )
        Spacer(Modifier.height(10.dp))
        val dash = "–"
        if (!notRunning) GlanceRow(
            stringResource(R.string.kusi_calm_glance_eventual_estimate),
            glance.eventualMgdl?.let { f.glucose(it, mmol) } ?: dash, null, SheetTags.GLANCE_EVENTUAL,
            valueColor = if (outdated) c.text3 else c.text2, valueSize = 20
        )
        // SF10: purple only while a temp target runs (purple means a temp target everywhere else)
        glance.targetMgdl?.let {
            GlanceRow(
                stringResource(R.string.kusi_calm_target), f.glucose(it, mmol), null, SheetTags.GLANCE_STRIP,
                valueColor = when {
                    outdated                    -> c.text3
                    state.target.running != null -> c.purple
                    else                        -> c.text
                }
            )
        }
        // ISF exactly as reported: the run's value with the AutoISF factor, the profile ISF on its own line
        val isfUnit = stringResource(if (mmol) R.string.kusi_calm_glance_isf_unit_mmol else R.string.kusi_calm_glance_isf_unit_mgdl)
        val isfValue = glance.isfMgdl?.let { isfText(it, mmol) + "\u00A0" + isfUnit } ?: dash
        val factorText = glance.autoIsf?.finalFactor?.let { stringResource(R.string.kusi_calm_glance_autoisf_factor, factor(it)) }
        GlanceRow(
            stringResource(R.string.kusi_calm_glance_isf),
            listOfNotNull(isfValue, factorText).joinToString(" · "),
            glance.profileIsfMgdl?.let { stringResource(R.string.kusi_calm_glance_profile_isf, isfText(it, mmol) + "\u00A0" + isfUnit) },
            SheetTags.GLANCE_ISF, valueColor = valueColor
        )
        glance.autoIsf?.let { a ->
            GlanceRow(
                stringResource(R.string.kusi_calm_glance_autoisf),
                a.finalFactor?.let { "×\u00A0${factor(it)}" } ?: dash,
                stringResource(R.string.kusi_calm_glance_autoisf_parts, opt(a.acce), opt(a.bg), opt(a.pp), opt(a.dura)),
                SheetTags.GLANCE_AUTOISF, valueColor = valueColor
            )
        }
        glance.autosensRatio?.let { GlanceRow(stringResource(R.string.kusi_calm_glance_autosens), "×\u00A0${factor(it)}", null, SheetTags.GLANCE_AUTOSENS, valueColor = valueColor) }
        glance.iobU?.let { GlanceRow(stringResource(R.string.kusi_calm_glance_iob), f.insulin(it) + "\u00A0" + stringResource(R.string.kusi_calm_unit_u), null, SheetTags.GLANCE_IOB, valueColor = valueColor) }
        glance.autoIsf?.smbOn?.let { on ->
            val reason = glance.autoIsf.smbOffReason?.takeIf { it.isNotBlank() }
            GlanceRow(
                stringResource(R.string.kusi_calm_glance_smb),
                stringResource(if (on) R.string.kusi_calm_glance_smb_on else R.string.kusi_calm_glance_smb_off),
                if (!on && reason != null) stringResource(R.string.kusi_calm_glance_smb_off_reason, reason) else null,
                SheetTags.GLANCE_SMB_ON, valueColor = valueColor
            )
        }
        // the newest three SMBs, as stored
        if (recentSmbs.isNotEmpty()) {
            val u = stringResource(R.string.kusi_calm_unit_u)
            val lines = recentSmbs.map { "${f.time(it.t)} · ${f.bolus(it.amount)}\u00A0$u" }
            GlanceRow(stringResource(R.string.kusi_calm_glance_last_smbs), lines.first(), lines.drop(1).joinToString("\n").ifEmpty { null }, SheetTags.GLANCE_SMBS)
        }
        Spacer(Modifier.height(6.dp))
        // what the run asked for, after the constraints; hidden once the loop is not running (C33)
        if (!notRunning) {
            val asked = buildList {
                if (glance.tbrMinutes != null && glance.tbrRate != null)
                    add(stringResource(R.string.kusi_calm_glance_tbr, f.insulin(glance.tbrRate), glance.tbrMinutes))
                if (glance.tbrMinutes != null && glance.tbrPercent != null)
                    add(stringResource(R.string.kusi_calm_glance_tbr_percent, glance.tbrPercent, glance.tbrMinutes))
                glance.smbU?.let { add(stringResource(R.string.kusi_calm_glance_smb_amount, f.insulin(it))) }
                glance.carbsReq?.let { add(stringResource(R.string.kusi_calm_glance_carbs, it)) }
            }
            GlanceRow(
                stringResource(R.string.kusi_calm_glance_asked),
                asked.firstOrNull() ?: stringResource(R.string.kusi_calm_glance_no_change),
                asked.drop(1).joinToString("\n").ifEmpty { null },
                SheetTags.GLANCE_ASKED, valueColor = valueColor
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun GlanceRow(label: String, value: String, sub: String?, tag: String, valueColor: Color? = null, valueSize: Int = 18) {
    val c = LocalCalmColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.surface2)
            .border(1.dp, c.hair, RoundedCornerShape(16.dp))
            .semantics(mergeDescendants = true) { }
            .testTag(tag)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // two lines at most: "AAPS eventual BG (estimate)" wraps at a large font instead of being cut
        FitText(label, c.text2, 15.sp, modifier = Modifier.weight(1f), maxLines = 2)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1.4f), horizontalAlignment = Alignment.End) {
            FitText(value, valueColor ?: c.text, valueSize.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
            sub?.let { FitText(it, c.text2, 13.sp, maxLines = 4, minSize = 10.sp) }
        }
    }
}

/** ISF in the user's unit: mmol/L per U with one decimal, mg/dL per U whole (the widgets' comma) */
private fun isfText(mgdl: Double, mmol: Boolean): String =
    if (mmol) WidgetLogic.decimal(mgdl / Constants.MMOLL_TO_MGDL, 1) else WidgetLogic.decimal(mgdl, 0)

private fun factor(v: Double): String = WidgetLogic.decimal(v, 2)

private fun opt(v: Double?): String = v?.let { factor(it) } ?: "–"
