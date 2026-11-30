package app.aaps.kusi.calmhome.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import app.aaps.kusi.calmhome.model.PodProblem
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.model.Capsule
import app.aaps.kusi.calmhome.model.DeviceLife
import app.aaps.kusi.calmhome.model.LoopGlyph
import app.aaps.kusi.calmhome.model.LoopSegment
import app.aaps.kusi.calmhome.model.LoopWord
import app.aaps.kusi.calmhome.model.PodSegment
import app.aaps.kusi.calmhome.model.Tone

/**
 * Row 1: the capsule `Loop 1 min · Pod 1d 4h left · Sensor 9d left`, full width and centred (design §4.1, §4.3).
 * Every segment is labelled, every tone comes with a glyph or a word, every tap target is at least 48 dp.
 *
 * Ship round:
 * - C20: nothing is cut with "…" or broken inside a word. When the row does not fit, in this order: the pill becomes
 *   "AAPS ›", the values go from 15 to 13 sp, "left" moves to its own line (a problem word of two words wraps between
 *   them), a quiet sensor gives its room to the others, and last the values go to 12 sp ([CapsuleFit]). "left" is
 *   never dropped (beta MF6: a bare "1d 4h" reads as the pod's age).
 * - Loop adoption 1: the pod segment names the most important pod fact ([PodRules]); pod and sensor values are quiet
 *   (text2) until the stock warning level, the loop value stays text1 (the safety number).
 * - Loop adoption 9: while AAPS's queue talks to the pump, the loop glyph's stroke breathes (2 → 3 dp over 1 s, at most
 *   60 s; never with "Remove animations").
 * - C35: a Dash past its life shows the driver's own end time, "stops 02:40", in red.
 * - Redesign 29 Nov 2026 (SCALE_REVIEW §5.4): a 44 dp capsule drawn in a 48 dp row (each segment a 48 dp target),
 *   labels 11 sp, values 15 sp, "left" 11 sp; grey and white while all is fine (the loop glyph grey, no status colour).
 * - Distinct designs (29 Nov 2026, owner: "full aaps and more are the add ons"): the capsule is the whole row, full
 *   width and centred (Full AAPS moved to the bottom row, [BottomRow]); its material is the design's [style] (the
 *   capsule slot, [CalmStyle.capsule]: Family's glass, the plain surface with a hairline edge in the light palette); its
 *   content is shared. R1: a red segment that has an action shows a small chevron after its value, in the value's
 *   colour (Pod "Not reached", Fault, Suspended, No pod, Empty, the critical reservoir, "stops 02:40", a red loop), so
 *   the tap is visible; amber and neutral segments stay without one.
 */
@Composable
internal fun StatusRow(
    capsule: Capsule,
    onLoop: (() -> Unit)?,
    onPod: (() -> Unit)?,
    onSensor: (() -> Unit)?,
    modifier: Modifier = Modifier,
    style: ControlStyle = CalmStyles.FAMILY.capsule
) {
    val c = LocalCalmColors.current
    val f = LocalCalmFormat.current
    val texts = capsuleTexts(capsule, f, loopTaps = onLoop != null, podTaps = onPod != null, sensorTaps = onSensor != null)
    val tm = rememberTextMeasurer()
    val density = LocalDensity.current
    // the theme's text style the segments draw with (on the phone the app's Material type and its tracking)
    val base = LocalTextStyle.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val level = remember(texts, constraints.maxWidth, density.fontScale, base) {
            CapsuleFit.level(constraints.maxWidth, texts.sensorQuiet, texts.alarm) { lvl -> CapsuleFit.width(lvl, texts, tm, density, base) }
        }
        val showSensor = !CapsuleFit.hideSensor(level, texts)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = CalmSize.TOUCH)
                // the capsule is drawn 44 dp tall (2 dp inset) inside the 48 dp row of targets
                .drawBehind {
                    val inset = ((size.height - CalmSize.CAPSULE.toPx()) / 2f).coerceIn(0f, 2.dp.toPx())
                    drawControl(style, c, insetV = inset.toDp(), fallbackFill = c.surface, fallbackEdge = c.hair)
                }
                .clip(RoundedCornerShape(CalmSize.TOUCH / 2))
                .padding(horizontal = CalmSize.CAPSULE_END),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            // natural widths (MF2): CapsuleFit has measured that they fit, so no segment is squeezed into a share
            LoopSegmentView(capsule.loop, texts.loop, capsule.working, onLoop, level, texts.loopChevron, Modifier)
            capsule.pod?.let {
                Divider()
                PodSegmentView(it, texts.pod!!, onPod, level, texts.podChevron, Modifier)
            }
            capsule.sensor?.takeIf { showSensor }?.let {
                Divider()
                LifeSegment(texts.sensorLabel, it, texts.sensor!!, onSensor, level, texts.sensorChevron, Modifier)
            }
        }
    }
}

/** The words of the capsule, resolved once: what [CapsuleFit] measures is exactly what is drawn */
@Immutable
internal data class CapsuleTexts(
    val loopLabel: String,
    val loop: String,
    val podLabel: String?,
    val pod: SegmentText?,
    val sensorLabel: String,
    val sensor: SegmentText?,
    /** R1: the segment is red and has an action: a chevron after its value (measured, [CapsuleFit.width]) */
    val loopChevron: Boolean = false,
    val podChevron: Boolean = false,
    val sensorChevron: Boolean = false,
    /** the sensor is at its normal level: it may give its room to an alarm word ([CapsuleFit.NO_QUIET_SENSOR]) */
    val sensorQuiet: Boolean = false,
    /** the loop or the pod shows a word in amber or red: a quiet sensor gives its room before anything wraps */
    val alarm: Boolean = false
)

/**
 * A value ("1d 4h", "18 U", "Not reached") and its suffix (" left", " old"). From [CapsuleFit.WRAP] the suffix stands
 * on its own line and a value of several words wraps between them ([lines]); it is never dropped (MF6).
 */
@Immutable
internal data class SegmentText(val value: String, val suffix: String?) {

    /** The lines this text takes at [level]: one up to [CapsuleFit.SMALL]; from [CapsuleFit.WRAP] its words, then the suffix */
    fun lines(level: Int): List<String> =
        if (level < CapsuleFit.WRAP) listOf(value + (suffix ?: ""))
        else value.split(' ').filter { it.isNotEmpty() } + listOfNotNull(suffix?.trim(' ', '\u00A0'))

    /**
     * The value as drawn at [level]: from [CapsuleFit.WRAP] one word per line, by explicit breaks, so the laid-out
     * width is the measured one ([lines]); a value with room would otherwise stay on one line and squeeze the next
     * segment ("Sensor" cut, "übri/g" in the fixer round's clip audit)
     */
    fun valueAt(level: Int): String = if (level < CapsuleFit.WRAP) value else value.split(' ').filter { it.isNotEmpty() }.joinToString("\n")
}

@Composable
private fun capsuleTexts(capsule: Capsule, f: CalmFormat, loopTaps: Boolean, podTaps: Boolean, sensorTaps: Boolean): CapsuleTexts {
    val loop = capsule.loop
    // open loop and LGS past the amber age: the word stays in front of the age, "LGS 16 min" (safety review M1)
    val minutesText = loop.minutes?.let { stringResource(R.string.kusi_calm_minutes, it.toInt()) }
    val loopText = when {
        minutesText != null && (loop.word == LoopWord.OPEN || loop.word == LoopWord.LGS) -> loopWordText(loop.word) + " " + minutesText
        minutesText != null                                                                -> minutesText
        else                                                                               -> loopWordText(loop.word)
    }
    val pod = capsule.pod
    return CapsuleTexts(
        loopLabel = stringResource(R.string.kusi_calm_capsule_loop),
        loop = loopText,
        podLabel = pod?.let { stringResource(if (it.patchPump) R.string.kusi_calm_capsule_pod else R.string.kusi_calm_capsule_cannula) },
        pod = pod?.let { podText(it, f) },
        sensorLabel = stringResource(R.string.kusi_calm_capsule_sensor),
        sensor = capsule.sensor?.let { lifeText(it) },
        loopChevron = loopTaps && red(loop.tone),
        podChevron = podTaps && pod != null && podRed(pod),
        sensorChevron = sensorTaps && capsule.sensor?.level == DeviceLife.Level.CRITICAL,
        sensorQuiet = capsule.sensor?.let { it.level == DeviceLife.Level.NORMAL && !it.overdue } == true,
        alarm = pod?.problem != null || pod?.stopsAt != null || loop.tone == Tone.RED || loop.tone == Tone.AMBER
    )
}

@Composable
private fun podText(p: PodSegment, f: CalmFormat): SegmentText {
    p.problem?.let { problem ->
        return SegmentText(
            when (problem) {
                PodProblem.FAULT              -> stringResource(R.string.kusi_calm_pod_fault)
                PodProblem.NONE               -> stringResource(R.string.kusi_calm_pod_none)
                PodProblem.NOT_REACHED        -> stringResource(R.string.kusi_calm_pod_not_reached)
                PodProblem.SUSPENDED          -> stringResource(R.string.kusi_calm_pod_suspended)
                PodProblem.EMPTY              -> stringResource(R.string.kusi_calm_pod_empty)
                PodProblem.RESERVOIR_CRITICAL,
                PodProblem.RESERVOIR_LOW      -> stringResource(R.string.kusi_calm_pod_units, f.number(p.reservoirU ?: 0.0, 0))
            },
            // SF15: "18 U left", the amount is never read as an age; the tone adds the severity
            if (problem == PodProblem.RESERVOIR_LOW || problem == PodProblem.RESERVOIR_CRITICAL) "\u00A0" + stringResource(R.string.kusi_calm_pod_units_left) else null
        )
    }
    p.stopsAt?.let { return SegmentText(stringResource(R.string.kusi_calm_pod_stops, f.time(it)), null) }
    return p.life?.let { lifeText(it) } ?: SegmentText("–", null)
}

@Composable
private fun lifeText(life: DeviceLife.Life): SegmentText {
    // Overdue: the age ("11d old"), never a "0 min left"; the word is never dropped (MF6)
    val span = spanText(if (life.overdue) life.ageMs else life.leftMs)
    val word = stringResource(if (life.overdue) R.string.kusi_calm_old else R.string.kusi_calm_left)
    return SegmentText(span, "\u00A0$word")
}

/** R1: a red tone (a red segment with an action gets its chevron) */
private fun red(t: Tone): Boolean = t == Tone.RED || t == Tone.URGENT

/** R1: the pod segment is red: a red problem word, "stops 02:40", or its life at the critical level */
private fun podRed(p: PodSegment): Boolean = when {
    p.problem != null -> red(p.problem.tone)
    p.stopsAt != null -> true
    else              -> p.life?.level == DeviceLife.Level.CRITICAL
}

/**
 * C20 / MF2 / MF6: the capsule's overflow order, measured, never an ellipsis, never a break inside a word, never
 * without "left". Level 0 = everything; 1 = values at 13 sp; 2 = only while the loop or the pod shows an alarm word: a
 * quiet sensor (normal level) gives its room, so row 1 keeps one line and the middle its height (fixer round); 3 =
 * "left" on its own line and a value of several words on one line per word; 4 = a quiet sensor is not shown; 5 = values
 * at 12 sp (the last resort, nothing is measured beyond it). Distinct designs: the capsule is the whole row, so the
 * Full AAPS pill and its "AAPS ›" level are gone, and the freed width keeps the values at 15 sp more often.
 */
internal object CapsuleFit {

    const val SMALL = 1
    const val ALARM_NO_SENSOR = 2
    const val WRAP = 3
    const val NO_QUIET_SENSOR = 4
    const val TINY = 5

    /** Whether the sensor segment gives its room at [level] */
    fun hideSensor(level: Int, t: CapsuleTexts): Boolean =
        t.sensorQuiet && (level >= NO_QUIET_SENSOR || (t.alarm && level >= ALARM_NO_SENSOR))

    /** Redesign (SCALE_REVIEW §7): 15 sp, then 13, then 12 */
    fun valueSp(level: Int): Float = when {
        level >= TINY  -> 12f
        level >= SMALL -> 13f
        else           -> 15f
    }

    /**
     * The first level whose [width] fits [maxWidth]; [NO_QUIET_SENSOR] only applies when [sensorQuiet],
     * [ALARM_NO_SENSOR] only with an [alarm] word as well
     */
    fun level(maxWidth: Int, sensorQuiet: Boolean, alarm: Boolean = false, width: (Int) -> Int): Int =
        (0 until TINY).firstOrNull {
            (it != NO_QUIET_SENSOR || sensorQuiet) && (it != ALARM_NO_SENSOR || (sensorQuiet && alarm)) && width(it) <= maxWidth
        } ?: TINY

    /**
     * The width row 1 needs at [level], px: the segments (their widest line, R1's chevron), the dividers and the capsule's
     * ends; measured on [base], the theme's text style the segments draw with (its tracking widens them on the phone)
     */
    fun width(level: Int, t: CapsuleTexts, tm: TextMeasurer, d: Density, base: TextStyle = TextStyle.Default): Int {
        val value = base.merge(TextStyle(fontSize = valueSp(level).sp, fontWeight = FontWeight.SemiBold))
        val label = base.merge(TextStyle(fontSize = CalmType.CAPTION, fontWeight = FontWeight.Medium))
        fun w(text: String, style: TextStyle) = tm.measure(text, style, maxLines = 1, softWrap = false).size.width
        val chevron = with(d) { (CalmSize.SEGMENT_CHEVRON_GAP + CalmSize.SEGMENT_CHEVRON).roundToPx() }
        fun seg(lbl: String, v: SegmentText?, valueText: String? = null, leading: Int = 0, chevronAfter: Boolean = false): Int {
            val lines = valueText?.let { listOf(it) } ?: v?.lines(level) ?: listOf("")
            val valueW = lines.maxOf { w(it, value) } + if (chevronAfter) chevron else 0
            // +2 px: a measured width rounds down, a laid-out text must never come out one pixel short
            return with(d) { (CalmSize.SEGMENT_PAD * 2).roundToPx() } + leading + maxOf(w(lbl, label), valueW) + 2
        }
        val loop = seg(t.loopLabel, null, t.loop, leading = with(d) { (CalmSize.LOOP_GLYPH + 6.dp).roundToPx() }, chevronAfter = t.loopChevron)
        val pod = t.pod?.let { seg(t.podLabel ?: "", it, chevronAfter = t.podChevron) + with(d) { 1.dp.roundToPx() } } ?: 0
        val sensor = t.sensor?.takeIf { !hideSensor(level, t) }?.let { seg(t.sensorLabel, it, chevronAfter = t.sensorChevron) + with(d) { 1.dp.roundToPx() } } ?: 0
        return loop + pod + sensor + with(d) { (CalmSize.CAPSULE_END * 2).roundToPx() }
    }
}

@Composable
private fun Divider() {
    val c = LocalCalmColors.current
    Box(
        Modifier
            .width(1.dp)
            .height(CalmSize.CAPSULE_DIVIDER)
            .background(c.hair)
    )
}

@Composable
private fun Segment(
    label: String,
    a11y: String,
    onClick: (() -> Unit)?,
    modifier: Modifier,
    leading: (@Composable () -> Unit)? = null,
    /** R1: the chevron after the value, in this colour (a red segment with an action); null = none */
    chevron: Color? = null,
    value: @Composable () -> Unit
) {
    val c = LocalCalmColors.current
    Row(
        modifier = modifier
            .heightIn(min = CalmSize.TOUCH)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .clearAndSetSemantics {
                contentDescription = a11y
                if (onClick != null) role = Role.Button
            }
            .padding(horizontal = CalmSize.SEGMENT_PAD, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(6.dp))
        }
        Column {
            Text(label, color = c.text3, fontSize = CalmType.CAPTION, lineHeight = CalmType.CAPTION_LINE, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false)
            if (chevron == null) value()
            else Row(verticalAlignment = Alignment.CenterVertically) {
                value()
                Spacer(Modifier.width(CalmSize.SEGMENT_CHEVRON_GAP))
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = chevron,
                    modifier = Modifier.size(CalmSize.SEGMENT_CHEVRON).testTag(CapsuleTags.CHEVRON)
                )
            }
        }
    }
}

/**
 * A capsule value: one line up to [CapsuleFit.SMALL]; from [CapsuleFit.WRAP] the lines of [SegmentText.lines] (the
 * caller puts "left" after a line break), wrapping only between words (C20); never an ellipsis
 */
@Composable
private fun SegmentValue(text: AnnotatedString, level: Int) {
    Text(
        text,
        fontSize = CapsuleFit.valueSp(level).sp,
        lineHeight = (CapsuleFit.valueSp(level) * 1.15f).sp,
        maxLines = if (level >= CapsuleFit.WRAP) 4 else 1,
        softWrap = level >= CapsuleFit.WRAP
    )
}

@Composable
private fun LoopSegmentView(s: LoopSegment, valueText: String, working: Boolean, onClick: (() -> Unit)?, level: Int, chevron: Boolean, modifier: Modifier) {
    val c = LocalCalmColors.current
    // Redesign: grey and white while all is fine (the glyph grey, the minutes white); any other tone colours both
    val toneColor = if (s.tone == Tone.OK) c.text2 else c.tone(s.tone)
    val valueColor = if (s.tone == Tone.OK) c.text else toneColor
    // spoken: "Loop ran 4 minutes ago, closed loop" (step 5, Loop adoption 2)
    val spokenMinutes = s.minutes?.let { pluralStringResource(R.plurals.kusi_calm_a11y_minutes, it.toInt(), it.toInt()) }
    val spoken = when {
        spokenMinutes != null && (s.word == LoopWord.OPEN || s.word == LoopWord.LGS) -> loopWordText(s.word) + ", " + spokenMinutes
        else                                                                         -> spokenMinutes ?: valueText
    }
    val a11y = if (s.word == LoopWord.UNKNOWN) stringResource(R.string.kusi_calm_a11y_loop_unknown)
    else stringResource(R.string.kusi_calm_a11y_loop, spoken)
    Segment(
        label = stringResource(R.string.kusi_calm_capsule_loop),
        a11y = a11y,
        onClick = onClick,
        modifier = modifier,
        leading = { BreathingGlyph(s.glyph, toneColor, working, Modifier.size(CalmSize.LOOP_GLYPH)) },
        chevron = valueColor.takeIf { chevron }
    ) {
        SegmentValue(AnnotatedString(valueText, SpanStyle(color = valueColor, fontWeight = FontWeight.SemiBold)), level)
    }
}

/**
 * Loop adoption 9: the glyph's stroke breathes from 2 to 3 dp over 1 s, reversing, while [working]; it stops when the
 * command is done or after [BREATH_MAX_MS]. Off with "Remove animations" (the animator scale is 0, so the transition
 * never runs) and in the background (no frames).
 */
@Composable
private fun BreathingGlyph(glyph: LoopGlyph, color: Color, working: Boolean, modifier: Modifier) {
    var expired by remember(working) { mutableStateOf(false) }
    LaunchedEffect(working) {
        if (working) {
            delay(BREATH_MAX_MS)
            expired = true
        }
    }
    if (working && !expired) {
        val t = rememberInfiniteTransition(label = "calm_loop_breath")
        val stroke by t.animateFloat(2f, 3f, infiniteRepeatable(tween(1_000), RepeatMode.Reverse), label = "calm_loop_stroke")
        Canvas(modifier.fillMaxHeight().testTag(CapsuleTags.BREATHING)) { drawLoopGlyph(glyph, color, stroke.dp.toPx()) }
    } else LoopGlyphView(glyph, color, modifier)
}

/** At most this long the loop glyph breathes for one command (Loop adoption 9) */
const val BREATH_MAX_MS = 60_000L

object CapsuleTags {

    const val BREATHING = "calm_capsule_breathing"

    /** R1: the chevron after a red segment's value that has an action */
    const val CHEVRON = "calm_capsule_chevron"
}

@Composable
fun loopWordText(w: LoopWord?): String = when (w) {
    LoopWord.PAUSED  -> stringResource(R.string.kusi_calm_loop_paused)
    LoopWord.STOPPED -> stringResource(R.string.kusi_calm_loop_stopped)
    LoopWord.OFF     -> stringResource(R.string.kusi_calm_loop_off)
    LoopWord.OPEN    -> stringResource(R.string.kusi_calm_loop_open)
    LoopWord.LGS     -> stringResource(R.string.kusi_calm_loop_lgs)
    LoopWord.UNKNOWN, null -> "–"
}

@Composable
private fun PodSegmentView(p: PodSegment, text: SegmentText, onClick: (() -> Unit)?, level: Int, chevron: Boolean, modifier: Modifier) {
    val c = LocalCalmColors.current
    val label = stringResource(if (p.patchPump) R.string.kusi_calm_capsule_pod else R.string.kusi_calm_capsule_cannula)
    val problem = p.problem
    when {
        problem != null || p.stopsAt != null -> {
            // a word (or "18 U", "stops 02:40") in place of the time left, in its tone (Loop adoption 1, C35)
            val color = c.tone(problem?.tone ?: Tone.RED)
            val spoken = when (problem) {
                PodProblem.RESERVOIR_LOW      -> stringResource(R.string.kusi_calm_a11y_pod_units_low, text.value)
                PodProblem.RESERVOIR_CRITICAL -> stringResource(R.string.kusi_calm_a11y_pod_units_very_low, text.value)
                else                          -> text.value
            }
            Segment(label, stringResource(R.string.kusi_calm_a11y_life, label, spoken), onClick, modifier, chevron = color.takeIf { chevron }) {
                SegmentValue(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold)) { append(text.valueAt(level)) }
                        text.suffix?.let { suffix ->
                            withStyle(SpanStyle(color = color, fontSize = CalmType.SUFFIX_OF_TITLE)) { append(if (level >= CapsuleFit.WRAP) "\n" + suffix.trim(' ', '\u00A0') else suffix) }
                        }
                    },
                    level
                )
            }
        }

        p.life != null                        -> LifeSegment(label, p.life, text, onClick, level, chevron, modifier)
        else                                  -> Segment(label, label, onClick, modifier) { SegmentValue(AnnotatedString("–", SpanStyle(color = c.text3)), level) }
    }
}

@Composable
private fun LifeSegment(label: String, life: DeviceLife.Life, text: SegmentText, onClick: (() -> Unit)?, level: Int, chevron: Boolean, modifier: Modifier) {
    val c = LocalCalmColors.current
    // Redesign: white while all is fine ("left" grey), amber and red from the stock warning levels (Loop adoption 1)
    val color = when (life.level) {
        DeviceLife.Level.NORMAL   -> c.text
        DeviceLife.Level.WARNING  -> c.amber
        DeviceLife.Level.CRITICAL -> c.red
    }
    // spoken: "Pod, 1 day 4 hours left" (step 5)
    val spokenAmount = spokenSpan(if (life.overdue) life.ageMs else life.leftMs)
    val spoken = stringResource(if (life.overdue) R.string.kusi_calm_a11y_span_old else R.string.kusi_calm_a11y_span_left, spokenAmount)
    Segment(label, stringResource(R.string.kusi_calm_a11y_life, label, spoken), onClick, modifier, chevron = color.takeIf { chevron }) {
        SegmentValue(
            buildAnnotatedString {
                withStyle(SpanStyle(color = color, fontWeight = FontWeight.SemiBold)) { append(text.valueAt(level)) }
                // MF6: "left" / "old" always; from WRAP on its own line
                text.suffix?.let { suffix ->
                    withStyle(SpanStyle(color = if (life.level == DeviceLife.Level.NORMAL) c.text2 else color, fontSize = CalmType.SUFFIX_OF_TITLE)) {
                        append(if (level >= CapsuleFit.WRAP) "\n" + suffix.trim(' ', '\u00A0') else suffix)
                    }
                }
            },
            level
        )
    }
}

/** The loop glyph: a shape per state, so the state never rests on colour alone */
@Composable
fun LoopGlyphView(glyph: LoopGlyph, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxHeight()) { drawLoopGlyph(glyph, color) }
}

fun DrawScope.drawLoopGlyph(glyph: LoopGlyph, color: Color, strokePx: Float? = null) {
    val w = size.minDimension
    val stroke = strokePx ?: (w * 0.14f)
    val r = (w - stroke) / 2f
    val ring = Stroke(width = stroke, cap = StrokeCap.Round)
    when (glyph) {
        LoopGlyph.RING        -> drawCircle(color, r, center, style = ring)
        // Loop adoption 7: open loop and LGS, a ring with a 90° gap at the top (the watchdog's broken ring has its gap
        // on the right with an arrow head, so the two stay different)
        LoopGlyph.OPEN_RING   -> drawArc(color, -45f, 270f, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = ring)
        LoopGlyph.DASHED_RING -> drawCircle(color, r, center, style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(w * 0.18f, w * 0.14f))))
        LoopGlyph.BROKEN_RING -> drawArc(color, 40f, 280f, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = ring)
        LoopGlyph.PAUSE       -> {
            drawCircle(color, w / 2f, center)
            val bw = w * 0.13f
            val bh = w * 0.42f
            drawRect(Color.Black.copy(alpha = 0.55f), Offset(center.x - bw * 1.6f, center.y - bh / 2), Size(bw, bh))
            drawRect(Color.Black.copy(alpha = 0.55f), Offset(center.x + bw * 0.6f, center.y - bh / 2), Size(bw, bh))
        }

        LoopGlyph.STOP        -> {
            drawCircle(color, w / 2f, center)
            val s = w * 0.36f
            drawRoundRect(Color.Black.copy(alpha = 0.55f), Offset(center.x - s / 2, center.y - s / 2), Size(s, s), CornerRadius(s * 0.15f))
        }

        LoopGlyph.PLUG        -> {
            drawCircle(color, r, center, style = ring)
            drawLine(color, Offset(center.x - r * 0.35f, center.y - r * 0.55f), Offset(center.x - r * 0.35f, center.y + r * 0.1f), stroke)
            drawLine(color, Offset(center.x + r * 0.35f, center.y - r * 0.55f), Offset(center.x + r * 0.35f, center.y + r * 0.1f), stroke)
            drawLine(color, Offset(center.x, center.y + r * 0.1f), Offset(center.x, center.y + r * 0.6f), stroke)
        }

        LoopGlyph.CROSS       -> {
            drawCircle(color, r, center, style = ring)
            val d = r * 0.5f
            drawLine(color, Offset(center.x - d, center.y - d), Offset(center.x + d, center.y + d), stroke, StrokeCap.Round)
            drawLine(color, Offset(center.x + d, center.y - d), Offset(center.x - d, center.y + d), stroke, StrokeCap.Round)
        }
    }
}
