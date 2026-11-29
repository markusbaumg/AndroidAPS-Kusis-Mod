package app.aaps.kusi.calmhome.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import app.aaps.kusi.calmhome.R
import kotlinx.coroutines.delay

/** After this long without the first read, the loading screen says that AAPS has not answered yet */
const val CALM_LOADING_SLOW_MS = 10_000L

/**
 * Until the first read of the AAPS state has come back (review of steps 1–5): never a fake state, but **Full AAPS** at
 * once, and after [slowAfterMs] the words that AAPS has not answered yet. A stalled read (a busy database) never leaves
 * a blank screen without a way out. Full AAPS sits where it sits on the home screen: the bottom row's left chip.
 */
@Composable
fun CalmLoading(colors: CalmColors, onFullAaps: () -> Unit, modifier: Modifier = Modifier, slowAfterMs: Long = CALM_LOADING_SLOW_MS) {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(slowAfterMs)
        slow = true
    }
    val density = LocalDensity.current
    val capped = Density(density.density, density.fontScale.coerceAtMost(MAX_FONT_SCALE))
    CompositionLocalProvider(LocalCalmColors provides colors, LocalDensity provides capped) {
        Box(modifier.fillMaxSize().background(colors.bg).testTag(CalmTags.LOADING)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = CalmSize.GUTTER)
            ) {
                Spacer(Modifier.weight(1f))
                Text(
                    stringResource(if (slow) R.string.kusi_calm_loading_slow else R.string.kusi_calm_loading),
                    color = colors.text2, fontSize = 17.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
                )
                Spacer(Modifier.weight(1f))
                BottomRow(notesCount = 0, notesImportant = false, onNotes = {}, pumpActivity = {}, onFullAaps = onFullAaps)
            }
        }
    }
}
