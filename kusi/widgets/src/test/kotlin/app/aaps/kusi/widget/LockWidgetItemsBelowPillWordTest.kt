package app.aaps.kusi.widget

import app.aaps.core.data.configuration.Constants
import app.aaps.core.data.model.TrendArrow
import app.aaps.kusi.widget.LockWidgetLogic.Input
import app.aaps.kusi.widget.LockWidgetLogic.LIGHT
import app.aaps.kusi.widget.LockWidgetLogic.Model
import app.aaps.kusi.widget.LockWidgetLogic.Texts
import app.aaps.kusi.widget.LockWidgetLogic.Tier
import app.aaps.kusi.widget.LockWidgetLogic.text
import app.aaps.kusi.widget.WidgetLogic.BasalState
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.jupiter.api.Test

/**
 * [LockWidgetLogic.itemsBelowPillWord] (r8-language): at 192 x 99 dp the German "KEINE DATEN" does not fit
 * as a pill next to "– –" and goes into the one line of S, where it left no room for "seit gestern 23:40".
 * Since LW04 [LockWidgetLogic.fit] calls it before it leaves out what is too wide; `fit(…, belowPillWord = false)` is
 * fit without it, i.e. what LockWidget passed to itemsBelowPillWord up to LW04.
 */
class LockWidgetItemsBelowPillWordTest {

    private val now = 1_700_000_000_000L
    private val min = 60_000L
    private val de = Texts()
    private val en = Texts(
        pillLow = "LOW", pillHigh = "HIGH", pillStale = "OLD", pillNoData = "NO DATA", now = "now", ago = "%1\$s ago",
        lastLow = "last low", lastHigh = "last high", lastIn = "last in range", since = "since %1\$s", loopStalledShort = "Loop stalled",
        carbsLabel = "Carbs", tirLabel = "In range 24 h", insulin = "%1\$s U", basalRate = "%1\$s U/h"
    )

    private fun mmol(v: Double) = v * Constants.MMOLL_TO_MGDL

    private val inRange = Input(
        now = now, bgMgdl = mmol(6.4), bgTimestamp = now - 20_000L, arrow = TrendArrow.FLAT, mmol = true,
        iob = 2.95, cob = 25.0, aps = true, lastLoopRun = now - 2 * min, tir24h = 93
    )

    private fun noData(since: String, ageMin: Long = 45) = inRange.copy(bgTimestamp = now - ageMin * min, since = since)

    private fun List<LockWidgetLogic.Run>?.str() = this?.text()?.sp()
    private fun String.sp() = replace(LockWidgetLogic.NBSP, ' ').replace('\u2009', ' ')

    /** What LockWidget draws */
    private fun shown(i: Input, w: Float = 192f, h: Float = 99f, fs: Float = 1f, t: Texts = de): Pair<Tier, Model> =
        LockWidgetLogic.fit(i, w, h, fs, LIGHT, t)

    /** fit without itemsBelowPillWord: the pill word and the items after it in one line, too wide ones left out */
    private fun unmoved(i: Input, w: Float, h: Float, fs: Float, t: Texts): Pair<Tier, Model> =
        LockWidgetLogic.fit(i, w, h, fs, LIGHT, t, belowPillWord = false)

    /** What LockWidget drew up to LW04: itemsBelowPillWord after fit */
    private fun oldOrder(i: Input, w: Float, h: Float, fs: Float, t: Texts): Pair<Tier, Model> =
        LockWidgetLogic.itemsBelowPillWord(unmoved(i, w, h, fs, t), w, h, fs, t)

    @Test
    fun `German no data since yesterday at 192 x 99 - the time on its own line`() {
        val i = noData("gestern 23:40", ageMin = 14 * 60)
        val (tier, before) = unmoved(i, 192f, 99f, 1f, de)
        // what 3.4 drew too: the pill word in the line, "seit …" left out after it
        assertThat(tier).isEqualTo(Tier.S)
        assertThat(before.pillInMeta).isTrue()
        assertThat(before.meta.str()).isEqualTo("KEINE DATEN  ·  seit gestern 23:40  ·  zuletzt im Ziel 6,4")
        val (_, m) = shown(i)
        assertThat(m.pill).isNull()
        assertThat(m.meta.str()).isEqualTo("KEINE DATEN")
        assertThat(m.line3.str()).isEqualTo("seit gestern 23:40  ·  zuletzt im Ziel 6,4")
        assertThat(LockWidgetLogic.heightDp(m, Tier.S, 1f)).isAtMost(99f)
        // TalkBack reads all of it, the pill word first
        assertThat(m.plain(de).sp()).isEqualTo("– –, KEINE DATEN, seit gestern 23:40  ·  zuletzt im Ziel 6,4")
        // an older date too
        assertThat(shown(noData("26.11. 23:40", ageMin = 38 * 60)).second.line3.str()).startsWith("seit 26.11. 23:40")
        // and today: "KEINE DATEN  ·  seit 13:18" is estimated 201 dp wide, more than the 192 dp. The estimate errs wide, and
        // it decides here as it does for the digits: the time gets its own line rather than risk being left out
        val today = shown(noData("13:18")).second
        assertThat(today.meta.str()).isEqualTo("KEINE DATEN")
        assertThat(today.line3.str()).isEqualTo("seit 13:18  ·  zuletzt im Ziel 6,4")
    }

    @Test
    fun `unchanged where the next item fits after the pill word, where there is no next item, and in English`() {
        // a low in a slot too narrow for the TIEF pill: "TIEF  ·  jetzt" fits the line
        val low = inRange.copy(bgMgdl = mmol(3.4), arrow = TrendArrow.FORTY_FIVE_DOWN)
        val fitted = unmoved(low, 140f, 99f, 1f, de)
        assertThat(fitted.second.pillInMeta).isTrue()
        assertThat(fitted.second.meta.str()).startsWith("TIEF  ·  jetzt")
        assertThat(LockWidgetLogic.itemsBelowPillWord(fitted, 140f, 99f, 1f, de)).isEqualTo(fitted)
        assertThat(shown(low, 140f)).isEqualTo(fitted)
        // never a reading: nothing after the pill word
        val never = shown(inRange.copy(bgMgdl = null, bgTimestamp = null))
        assertThat(never.second.meta.str()).isEqualTo("KEINE DATEN")
        assertThat(never.second.line3).isNull()
        // English: "NO DATA" stays a pill, "since …" is the first item of the line
        val english = shown(noData("yesterday 23:40", ageMin = 14 * 60), t = en)
        assertThat(english.second.pillInMeta).isFalse()
        assertThat(english).isEqualTo(unmoved(noData("yesterday 23:40", ageMin = 14 * 60), 192f, 99f, 1f, en))
    }

    @Test
    fun `unchanged when the height has no room for the line`() {
        val i = noData("gestern 23:40", ageMin = 14 * 60)
        for ((w, h, fs) in listOf(Triple(192f, 80f, 1f), Triple(160f, 72f, 1f), Triple(192f, 99f, 1.3f))) {
            val fitted = unmoved(i, w, h, fs, de)
            assertWithMessage("$w x $h at $fs").that(LockWidgetLogic.itemsBelowPillWord(fitted, w, h, fs, de)).isEqualTo(fitted)
            assertWithMessage("$w x $h at $fs").that(shown(i, w, h, fs)).isEqualTo(fitted)
        }
    }

    @Test
    fun `the test app's badge counts - it goes in front of the line`() {
        val low = inRange.copy(bgMgdl = mmol(3.4), arrow = TrendArrow.FORTY_FIVE_DOWN)
        // "TIEF  ·  jetzt" fits 140 dp, "TEST  TIEF  ·  jetzt" does not
        val t = de.copy(badge = "TEST")
        val fitted = unmoved(low, 140f, 99f, 1f, t)
        val (_, m) = LockWidgetLogic.itemsBelowPillWord(fitted, 140f, 99f, 1f, t)
        assertThat(m.meta.str()).isEqualTo("TIEF")
        assertThat(m.line3.str()).isEqualTo("jetzt  ·  IOB 2,95 IE")
        assertThat(shown(low, 140f, t = t).second).isEqualTo(m)
    }

    @Test
    fun `every state, size and font scale - the moved line fits, nothing else changes`() {
        val states = listOf(
            inRange, inRange.copy(bgMgdl = mmol(3.4), arrow = TrendArrow.FORTY_FIVE_DOWN, basal = BasalState.Zero(25)),
            inRange.copy(bgMgdl = mmol(2.8), arrow = TrendArrow.DOUBLE_DOWN), inRange.copy(bgMgdl = mmol(13.2)),
            inRange.copy(bgTimestamp = now - 17 * min), inRange.copy(bgMgdl = mmol(3.4), bgTimestamp = now - 17 * min),
            noData("13:18"), noData("gestern 23:40", 14 * 60), noData("26.11. 23:40", 38 * 60),
            noData("13:18").copy(bgMgdl = mmol(3.4)), noData("13:18").copy(lastLoopRun = now - 45 * min),
            inRange.copy(bgMgdl = null, bgTimestamp = null)
        )
        val sizes = listOf(160f to 72f, 192f to 80f, 192f to 99f, 200f to 99f, 256f to 99f, 280f to 99f, 250f to 110f, 359f to 274f)
        var moved = 0
        for (t in listOf(de, en, de.copy(badge = "TEST"))) for (i in states) for ((w, h) in sizes) for (fs in listOf(0.85f, 1f, 1.15f, 1.3f)) {
            val fitted = unmoved(i, w, h, fs, t)
            val (tier, m) = LockWidgetLogic.itemsBelowPillWord(fitted, w, h, fs, t)
            val case = "$w x $h at $fs, ${fitted.second.meta.str()}"
            assertWithMessage(case).that(tier).isEqualTo(fitted.first)
            if (m == fitted.second) continue
            moved++
            val before = fitted.second
            assertWithMessage(case).that(m.copy(meta = before.meta, line3 = null)).isEqualTo(before)
            assertWithMessage(case).that((m.meta!! + LockWidgetLogic.Run(LockWidgetLogic.SEP, 0) + m.line3!!).str()).isEqualTo(before.meta.str())
            assertWithMessage(case).that(LockWidgetLogic.heightDp(m, Tier.S, fs)).isAtMost(h)
            val badge = if (t.badge.isEmpty()) emptyList() else listOf(LockWidgetLogic.Run(t.badge + "  ", 0, LockWidgetLogic.Weight.MEDIUM))
            assertWithMessage(case).that(LockWidgetLogic.lineWidthDp(badge + m.meta!!, LockWidgetLogic.spec(Tier.S).metaSp, fs)).isAtMost(w)
            assertWithMessage(case).that(LockWidgetLogic.lineWidthDp(m.line3!!.takeWhile { it.text != LockWidgetLogic.SEP }, LockWidgetLogic.spec(Tier.S).line3Sp, fs)).isAtMost(w)
        }
        assertThat(moved).isGreaterThan(0)
    }

    /**
     * LW04: called after [LockWidgetLogic.fit] (LockWidget up to LW04), the move came too late in small slots at a larger
     * font: "  ·  seit gestern 23:40" is wider than the line there, so fit had already left it out and only "KEINE DATEN"
     * was drawn. fit now moves the time below the pill word first. "  ·  zuletzt im Ziel 6,4" is wider than the line on
     * its own there, so it is left out of the moved line (it would be broken inside).
     */
    @Test
    fun `German small slots at a larger font keep seit gestern on the line below (LW04)`() {
        val yesterday = noData("gestern 23:40", ageMin = 14 * 60)
        for ((w, h, fs) in listOf(Triple(160f, 110f, 1.15f), Triple(176f, 110f, 1.15f), Triple(192f, 120f, 1.3f))) {
            val case = "$w x $h at $fs"
            val (oldTier, old) = oldOrder(yesterday, w, h, fs, de)
            assertWithMessage(case).that(old.meta.str()).isEqualTo("KEINE DATEN")
            assertWithMessage(case).that(old.line3).isNull()
            val (tier, m) = shown(yesterday, w, h, fs)
            assertWithMessage(case).that(tier).isEqualTo(oldTier)
            assertWithMessage(case).that(tier).isEqualTo(Tier.S)
            assertWithMessage(case).that(m.pill).isNull()
            assertWithMessage(case).that(m.meta.str()).isEqualTo("KEINE DATEN")
            assertWithMessage(case).that(m.line3.str()).isEqualTo("seit gestern 23:40")
            assertWithMessage(case).that(m.fontScale).isNull()
            assertWithMessage(case).that(LockWidgetLogic.heightDp(m, Tier.S, fs)).isAtMost(h)
            assertWithMessage(case).that(LockWidgetLogic.lineWidthDp(m.line3!!, LockWidgetLogic.spec(Tier.S).line3Sp, fs)).isAtMost(w)
            // TalkBack: the pill word first, then the time
            assertWithMessage(case).that(m.plain(de).sp()).isEqualTo("– –, KEINE DATEN, seit gestern 23:40")
            // on a fit result, itemsBelowPillWord changes nothing
            assertWithMessage(case).that(LockWidgetLogic.itemsBelowPillWord(tier to m, w, h, fs, de)).isEqualTo(tier to m)
        }
        // an older date, where it was left out too
        val older = noData("26.11. 23:40", ageMin = 38 * 60)
        assertThat(oldOrder(older, 160f, 110f, 1.15f, de).second.line3).isNull()
        assertThat(shown(older, 160f, 110f, 1.15f).second.line3.str()).isEqualTo("seit 26.11. 23:40")
        // LockStar's 192 x 99 at font scale 1 is unchanged: there the old order moved the time already
        for (i in listOf(yesterday, older, noData("13:18")))
            assertWithMessage(i.since!!).that(shown(i)).isEqualTo(oldOrder(i, 192f, 99f, 1f, de))
    }

    /**
     * Every state, size, font scale and language: fit (move, then leave out) draws what the old order (leave out, then
     * move) drew, except where the old order had left out the first item after the pill word although it fits the line
     * below on its own (LW04). There it draws that line too, and nothing else changes.
     */
    @Test
    fun `fit moves before it leaves out - more only where the old order lost the time (LW04)`() {
        val common = listOf(
            inRange, inRange.copy(bgMgdl = mmol(3.4), arrow = TrendArrow.FORTY_FIVE_DOWN, basal = BasalState.Zero(25)),
            inRange.copy(bgMgdl = mmol(2.8), arrow = TrendArrow.DOUBLE_DOWN), inRange.copy(bgMgdl = mmol(13.2)),
            inRange.copy(bgTimestamp = now - 17 * min), inRange.copy(lastLoopRun = now - 10 * min), inRange.copy(lastLoopRun = now - 20 * min),
            inRange.copy(bgMgdl = null, bgTimestamp = null)
        )
        // the dates as LockWidget.sinceText writes them on a German phone (24 h, as the owner's, and 12 h) and an English one
        val german24 = listOf(
            noData("13:18"), noData("gestern 23:40", 14 * 60), noData("26.11. 23:40", 38 * 60),
            noData("13:18").copy(bgMgdl = mmol(3.4)), noData("13:18").copy(lastLoopRun = now - 45 * min)
        )
        val german12 = listOf(noData("1:18 PM"), noData("gestern 11:40 PM", 14 * 60), noData("26.11. 11:40 PM", 38 * 60))
        val english = listOf(noData("1:18 PM"), noData("yesterday 11:40 PM", 14 * 60), noData("11/26 11:40 PM", 38 * 60))
        val widths = listOf(160f, 168f, 176f, 184f, 192f, 200f, 224f, 256f, 280f, 359f)
        val heights = listOf(72f, 80f, 99f, 104f, 110f, 120f, 140f, 170f, 274f)
        var changed = 0
        var lockStar = 0
        val runs = listOf(de to common + german24 + german12, en to common + english, de.copy(badge = "TEST") to common + german24)
        for ((t, states) in runs) for (i in states) for (w in widths) for (h in heights) for (fs in listOf(0.85f, 1f, 1.15f, 1.3f)) {
            val old = oldOrder(i, w, h, fs, t)
            val new = shown(i, w, h, fs, t)
            val case = "$w x $h at $fs, ${old.second.meta.str()} | ${new.second.line3.str()}"
            assertWithMessage(case).that(new.first).isEqualTo(old.first)
            if (new == old) continue
            changed++
            if (w == 192f && h == 99f && fs == 1f && i in german24) lockStar++
            val (o, m) = old.second to new.second
            // the old order had nothing below the pill word, the new one has the time there; the rest is the same
            assertWithMessage(case).that(o.pillInMeta).isTrue()
            assertWithMessage(case).that(o.line3).isNull()
            assertWithMessage(case).that(m.copy(line3 = null)).isEqualTo(o)
            assertWithMessage(case).that(m.meta.str()).isEqualTo(LockWidgetLogic.pillText(LockWidgetLogic.Pill.NO_DATA, t))
            assertWithMessage(case).that(m.line3.str()).startsWith(i.since!!.let { t.since.replace("%1\$s", it) })
            // it fits: the height, the first item of the moved line, and every item after a separator on its own
            val s = LockWidgetLogic.spec(Tier.S)
            val drawn = m.fontScale ?: fs
            assertWithMessage(case).that(LockWidgetLogic.heightDp(m, Tier.S, fs)).isAtMost(h)
            assertWithMessage(case).that(LockWidgetLogic.lineWidthDp(m.line3!!.takeWhile { it.text != LockWidgetLogic.SEP }, s.line3Sp, drawn)).isAtMost(w)
            var item = mutableListOf<LockWidgetLogic.Run>()
            for (r in m.line3!!.dropWhile { it.text != LockWidgetLogic.SEP } + LockWidgetLogic.Run(LockWidgetLogic.SEP, 0)) {
                if (r.text == LockWidgetLogic.SEP && item.isNotEmpty()) {
                    assertWithMessage("$case, item ${item.text()}").that(LockWidgetLogic.lineWidthDp(item, s.line3Sp, drawn)).isAtMost(w)
                    item = mutableListOf()
                }
                item += r
            }
        }
        // LW04 is real and it is all there is; LockStar's 192 x 99 at font scale 1 never changes on a German 24 h phone
        assertThat(changed).isGreaterThan(0)
        assertThat(lockStar).isEqualTo(0)
    }
}
