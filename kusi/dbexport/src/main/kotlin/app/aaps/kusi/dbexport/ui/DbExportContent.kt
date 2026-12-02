package app.aaps.kusi.dbexport.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.aaps.core.interfaces.protection.ProtectionCheck
import app.aaps.core.interfaces.protection.ProtectionResult
import app.aaps.core.ui.compose.ComposablePluginContent
import app.aaps.core.ui.compose.ToolbarConfig
import app.aaps.core.ui.compose.pump.KeepScreenOnEffect
import app.aaps.kusi.dbexport.DbExporter
import app.aaps.kusi.dbexport.ExportState
import app.aaps.kusi.dbexport.R
import kotlinx.coroutines.delay
import app.aaps.core.ui.R as CoreUiR

/**
 * KUSI: db-export. The plugin's screen. An export and a delete each ask first (the warning) and then for the
 * protection of the stock Maintenance screen (PREFERENCES), the same check as Maintenance → Export settings. While an
 * export runs and this screen is shown, the screen stays on, so the phone does not doze off in the middle of the copy.
 */
class DbExportContent(
    private val exporter: DbExporter,
    private val protectionCheck: ProtectionCheck
) : ComposablePluginContent {

    @Composable
    override fun Render(setToolbarConfig: (ToolbarConfig) -> Unit, onNavigateBack: () -> Unit, onSettings: (() -> Unit)?) {
        val title = stringResource(R.string.kusi_db_export)
        val back = stringResource(CoreUiR.string.back)
        LaunchedEffect(Unit) {
            setToolbarConfig(
                ToolbarConfig(
                    title = title,
                    navigationIcon = { IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = back) } },
                    actions = {}
                )
            )
            exporter.refreshCopies()
        }
        val state by exporter.state.collectAsStateWithLifecycle()
        val copies by exporter.copies.collectAsStateWithLifecycle()
        val copiesRead by exporter.copiesRead.collectAsStateWithLifecycle()
        var dialog by remember { mutableStateOf<DbExportDialog?>(null) }
        // the elapsed seconds of a running export
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        val running = state is ExportState.Running
        // while the copy runs and the screen is shown, the screen stays on (the stock effect of the pump wizards: it
        // takes back only what it added, so Overview's own "Keep screen on" stays as it is)
        if (running) KeepScreenOnEffect()
        LaunchedEffect(running) {
            while (running) {
                now = System.currentTimeMillis()
                delay(1000)
            }
            now = System.currentTimeMillis()
        }
        DbExportScreen(
            state = state,
            copies = copies,
            now = now,
            dialog = dialog,
            onDialog = { dialog = it },
            onExport = { guarded { exporter.export() } },
            onDelete = { guarded { exporter.deleteCopies() } },
            copiesRead = copiesRead
        )
    }

    private fun guarded(action: () -> Unit) =
        protectionCheck.requestProtection(ProtectionCheck.Protection.PREFERENCES) { if (it == ProtectionResult.GRANTED) action() }
}
