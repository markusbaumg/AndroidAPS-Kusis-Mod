package app.aaps.kusi.calmhome.ui

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow

/**
 * KUSI: calm wizard (build 1614, §23.29 W3). Where Calm home's blocks sit, for the calm sheet's placement (§23.5): the
 * hero's top and bottom, the capsule's bottom and the first block under the hero, in dp from the top of the sheet's
 * overlay. Both sides are window coordinates, so the status bar (and any inset) cancels out. Display only.
 */
data class CalmSheetAnchors(
    val heroTop: Float?,
    val heroBottom: Float?,
    val capsuleBottom: Float?,
    val belowHeroTop: Float?
)

/** Collects the blocks' window positions while Calm home is composed ([calmSheetAnchor]); the overlay reads [anchors] */
@Stable
class CalmSheetAnchorSink {

    enum class Kind { HERO, META, ROW1, PLOT, SUMMARY, LOOP_LINE, OVERLAY }

    private val spans = mutableStateMapOf<Kind, Pair<Float, Float>>()

    fun report(kind: Kind, topPx: Float, bottomPx: Float) {
        val now = topPx to bottomPx
        if (spans[kind] != now) spans[kind] = now
    }

    fun remove(kind: Kind) {
        spans.remove(kind)
    }

    /** The anchors in dp under the overlay's top ([density] px a dp); null before the hero and the overlay were placed */
    fun anchors(density: Float): CalmSheetAnchors? {
        val origin = spans[Kind.OVERLAY]?.first ?: return null
        val hero = spans[Kind.HERO] ?: return null
        fun dp(px: Float) = (px - origin) / density
        val heroBottomPx = maxOf(hero.second, spans[Kind.META]?.second ?: hero.second)
        val below = listOf(Kind.PLOT, Kind.SUMMARY, Kind.LOOP_LINE).mapNotNull { spans[it]?.first }.filter { it >= heroBottomPx - 0.5f * density }.minOrNull()
        return CalmSheetAnchors(
            heroTop = dp(hero.first),
            heroBottom = dp(heroBottomPx),
            capsuleBottom = spans[Kind.ROW1]?.second?.let { dp(it) },
            belowHeroTop = below?.let { dp(it) }
        )
    }
}

/** The sink of the Calm home on screen; null outside it (the blocks then report nothing) */
val LocalCalmSheetAnchors = staticCompositionLocalOf<CalmSheetAnchorSink?> { null }

/** Reports this block's span in window coordinates to Calm home's [CalmSheetAnchorSink], and forgets it when it leaves */
fun Modifier.calmSheetAnchor(kind: CalmSheetAnchorSink.Kind): Modifier = composed {
    val sink = LocalCalmSheetAnchors.current
    if (sink == null) Modifier
    else {
        DisposableEffect(sink, kind) { onDispose { sink.remove(kind) } }
        Modifier.onGloballyPositioned { c ->
            val y = c.positionInWindow().y
            sink.report(kind, y, y + c.size.height)
        }
    }
}
