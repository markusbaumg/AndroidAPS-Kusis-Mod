package app.aaps.kusi.calmhome.host

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.aaps.kusi.calmhome.R
import app.aaps.kusi.calmhome.ui.CalmTags
import app.aaps.kusi.calmhome.ui.sheets.InWindowSheetDefaults
import app.aaps.kusi.calmhome.ui.sheets.ignoreTouchesWhile
import kotlinx.coroutines.delay

/**
 * Calm home or the stock overview in the overview slot, never both (design §4.7, §7).
 *
 * - [enabled] false: [stock] only, exactly as without this module.
 * - Calm shown: [calm], which gets the "Full AAPS" action.
 * - Full AAPS shown: [stock] unchanged, with the "‹ Calm home" pill over it, and Back returns to Calm home.
 *
 * The Back handler is declared before the stock content, so the stock screen's own handlers (drawer, search, sheets),
 * composed after it, still win while they are open.
 *
 * C29: with "Remember Full AAPS" off ([rememberFull] false), coming back after [AWAY_RESET_MS] or more away
 * (ON_STOP to ON_START) shows Calm home again; under 10 min nothing changes. A cold start shows Calm home.
 *
 * Distinct designs (29 Nov 2026): Full AAPS sits bottom left on Calm home, where the stock screen's bottom bar has its
 * leftmost item (Treatments: bolus, carbs, QuickWizard). So after a switch from Calm home every touch that starts within
 * [SwitchRules.FULL_LOCKOUT_MS] is ignored over the stock screen, the whole gesture with it ([ignoreTouchesWhile], as an
 * in-window sheet does): the second tap of a double tap on Full AAPS never lands on a dosing entry.
 *
 * @param startFull the first screen: true = Full AAPS ("Remember Full AAPS" with Full AAPS last)
 * @param rememberFull the "Remember Full AAPS" setting
 * @param onShowFullChanged told on every switch, to remember the last screen (the hook writes only with [rememberFull])
 * @param clock now in ms, a parameter for the tests
 */
@Composable
fun CalmHomeSwitch(
    enabled: Boolean,
    startFull: Boolean,
    onShowFullChanged: (Boolean) -> Unit,
    rememberFull: Boolean = true,
    clock: () -> Long = System::currentTimeMillis,
    calm: @Composable (onFullAaps: () -> Unit) -> Unit,
    stock: @Composable () -> Unit
) {
    if (!enabled) {
        stock()
        return
    }
    var showFull by rememberSaveable { mutableStateOf(startFull) }
    val setFull: (Boolean) -> Unit = { full ->
        showFull = full
        onShowFullChanged(full)
    }
    // the double-tap guard after a switch from Calm home (never restored: a restart has no double tap to guard)
    var guarded by remember { mutableStateOf(false) }
    LaunchedEffect(guarded) {
        if (guarded) {
            delay(SwitchRules.FULL_LOCKOUT_MS)
            guarded = false
        }
    }
    var stoppedAt by rememberSaveable { mutableStateOf<Long?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { stoppedAt = clock() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        if (SwitchRules.backToCalm(rememberFull, stoppedAt, clock())) showFull = false
        stoppedAt = null
    }
    if (showFull) {
        NavigationBackHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = true,
            onBackCompleted = { setFull(false) }
        )
        Box(Modifier.fillMaxSize().ignoreTouchesWhile { guarded }.testTag(SwitchTags.FULL)) {
            stock()
            BackToCalmPill(
                onClick = { setFull(false) },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, bottom = SwitchRules.PILL_BOTTOM)
            )
        }
    } else calm {
        guarded = true
        setFull(true)
    }
}

object SwitchTags {

    /** Full AAPS shown: the stock screen with the pill, under the double-tap guard */
    const val FULL = "calm_switch_full"
}

/** C29, C30: the switch's rules, pure */
object SwitchRules {

    /** C29: away this long or longer with "Remember Full AAPS" off → Calm home on return */
    const val AWAY_RESET_MS = 10 * 60_000L

    /**
     * C30: the stock chrome at the bottom of Full AAPS, in dp above the navigation-bar inset: the M3 NavigationBar
     * (80, fixed), the quick-launch toolbar 8 above it (48 tall, full width minus 16 each side when it has many
     * actions), the FABs on the right. The pill sits 16 dp above the toolbar band on the left, so it covers no stock
     * control with or without the toolbar, at any font scale (all three heights are fixed dp).
     */
    val STOCK_NAV_BAR = 80.dp
    val STOCK_TOOLBAR_GAP = 8.dp
    val STOCK_TOOLBAR = 48.dp
    val PILL_BOTTOM = STOCK_NAV_BAR + STOCK_TOOLBAR_GAP + STOCK_TOOLBAR + 16.dp

    /**
     * After a switch from Calm home's Full AAPS (bottom left), touches over the stock screen are ignored this long: the
     * in-window sheets' [InWindowSheetDefaults.LOCKOUT_MS]
     */
    const val FULL_LOCKOUT_MS = InWindowSheetDefaults.LOCKOUT_MS

    fun backToCalm(rememberFull: Boolean, stoppedAt: Long?, now: Long): Boolean =
        !rememberFull && stoppedAt != null && now - stoppedAt >= AWAY_RESET_MS
}

/** "‹ Calm home" over Full AAPS, bottom left, above the stock bottom bar and quick-launch row, clear of the FABs (right) */
@Composable
fun BackToCalmPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier
            .shadow(6.dp, RoundedCornerShape(28.dp))
            .clip(RoundedCornerShape(28.dp))
            .background(scheme.inverseSurface)
            .clickable(onClick = onClick)
            .semantics { role = Role.Button }
            .testTag(CalmTags.BACK_TO_CALM)
            .heightIn(min = 52.dp)
            .padding(start = 12.dp, end = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null, tint = scheme.inverseOnSurface, modifier = Modifier.size(24.dp))
            Text(stringResource(R.string.kusi_calm_back_to_calm), color = scheme.inverseOnSurface, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
