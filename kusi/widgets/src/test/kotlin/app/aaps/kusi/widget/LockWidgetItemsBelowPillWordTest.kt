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
 * [LockWidgetLogic.itemsBelowPillWord] (r8-language): at the owner's 192 x 99 dp the German "KEINE DATEN" does not fit
 * as a pill next to "– –" and goes into the one line of S, where it left no room for "seit gestern 23:40".
 */
class LockWidgetItemsBelowPillWordTest {

    private val now = 1_700_000_000_000L
    private val min = 60_000L
    private val de = Texts()
    private val en = Texts(
        pillLow = "LOW", pillHigh = "HIGH", pillStale = "OLD", pillNoData = "NO DATA", now = "now", ago = "%1\$s ago",
        lastLow = "last low", lastHigh = "last high", lastIn = "last in range", since = "since %1\$s", loopStalledShort = "Loop stalled",
        carbsLabel = "Carbs", tirLabel = "In range 24 h"
    )

    private fun mmol(v: Double) = v * Constants.MMOLL_TO_MGDL

    private val inRange = Input(
        now = now, bgMgdl = mmol(6.4), bgTimestamp = now - 20_000L, arrow = TrendArrow.FLAT, mmol = true,
        iob = 2.95, cob = 25.0, aps = true, lastLoopRun = now - 2 * min, tir24h = 93
    )

    private fun noData(since: String, ageMin: Long = 45) = inRange.copy(bgTimestamp = now - ageMin * min, since = since)

    private fun List<LockWidgetLogic.Run>?.str() = this?.text()?.sp()
    private fun String.sp() = replace(LockWidgetLogic.NBSP, ' ').replace('\u2009', ' ')

    private fun shown(i: Input, w: Float = 192f, h: Float = 99f, fs: Float = 1f, t: Texts = de): Pair<Tier, Model> =
        LockWidgetLogic.itemsBelowPillWord(LockWidgetLogic.fit(i, w, h, fs, LIGHT, t), w, h, fs, t)

    @Test
    fun `German no data since yesterday at the owner's size - the time on its own line`() {
        val i = noData("gestern 23:40", ageMin = 14 * 60)
        val (tier, before) = LockWidgetLogic.fit(i, 192f, 99f, 1f, LIGHT, de)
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
        val fitted = LockWidgetLogic.fit(low, 140f, 99f, 1f, LIGHT, de)
        assertThat(fitted.second.pillInMeta).isTrue()
        assertThat(fitted.second.meta.str()).startsWith("TIEF  ·  jetzt")
        assertThat(LockWidgetLogic.itemsBelowPillWord(fitted, 140f, 99f, 1f, de)).isEqualTo(fitted)
        // never a reading: nothing after the pill word
        val never = shown(inRange.copy(bgMgdl = null, bgTimestamp = null))
        assertThat(never.second.meta.str()).isEqualTo("KEINE DATEN")
        assertThat(never.second.line3).isNull()
        // English: "NO DATA" stays a pill, "since …" is the first item of the line
        val english = shown(noData("yesterday 23:40", ageMin = 14 * 60), t = en)
        assertThat(english.second.pillInMeta).isFalse()
        assertThat(english).isEqualTo(LockWidgetLogic.fit(noData("yesterday 23:40", ageMin = 14 * 60), 192f, 99f, 1f, LIGHT, en))
    }

    @Test
    fun `unchanged when the height has no room for the line`() {
        val i = noData("gestern 23:40", ageMin = 14 * 60)
        for ((w, h, fs) in listOf(Triple(192f, 80f, 1f), Triple(160f, 72f, 1f), Triple(192f, 99f, 1.3f))) {
            val fitted = LockWidgetLogic.fit(i, w, h, fs, LIGHT, de)
            assertWithMessage("$w x $h at $fs").that(LockWidgetLogic.itemsBelowPillWord(fitted, w, h, fs, de)).isEqualTo(fitted)
        }
    }

    @Test
    fun `the test app's badge counts - it goes in front of the line`() {
        val low = inRange.copy(bgMgdl = mmol(3.4), arrow = TrendArrow.FORTY_FIVE_DOWN)
        // "TIEF  ·  jetzt" fits 140 dp, "TEST  TIEF  ·  jetzt" does not
        val t = de.copy(badge = "TEST")
        val fitted = LockWidgetLogic.fit(low, 140f, 99f, 1f, LIGHT, t)
        val (_, m) = LockWidgetLogic.itemsBelowPillWord(fitted, 140f, 99f, 1f, t)
        assertThat(m.meta.str()).isEqualTo("TIEF")
        assertThat(m.line3.str()).isEqualTo("jetzt  ·  IOB 2,95 U")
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
            val fitted = LockWidgetLogic.fit(i, w, h, fs, LIGHT, t)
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
}
