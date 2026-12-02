package app.aaps.kusi.dbexport.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.aaps.kusi.dbexport.ExportCopy
import app.aaps.kusi.dbexport.ExportNames
import app.aaps.kusi.dbexport.ExportState
import app.aaps.kusi.dbexport.ExportState.Reason
import app.aaps.kusi.dbexport.ExportState.Step
import app.aaps.kusi.dbexport.R
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The two questions of the screen */
enum class DbExportDialog { EXPORT, DELETE }

object DbExportTags {

    const val SCREEN = "kusi_db_export_screen"
    const val WARNING = "kusi_db_export_warning"
    const val EXPORT = "kusi_db_export_button"
    const val STATUS = "kusi_db_export_status"
    const val COPIES = "kusi_db_export_copies"
    const val DELETE = "kusi_db_export_delete"
    const val CONFIRM = "kusi_db_export_confirm"
    const val DISMISS = "kusi_db_export_dismiss"
    fun copy(name: String) = "kusi_db_export_copy_$name"
}

/**
 * KUSI: db-export. The screen behind Configuration → General → Database copy and Calm home → More → Database copy:
 * the warning first (what the copy holds, where it goes, that AAPS never sends it), the one button, the line of the
 * running or last export, and the copies in AAPS/exports with "Delete copies".
 *
 * Stateless: [DbExportContent] owns the state, the questions ([dialog]) and the protection check before an export or
 * a delete. [onExport] and [onDelete] are called only after the question was answered with yes. [copiesRead] is false
 * until the folder was looked at once ([copies] is null then too, which otherwise means no AAPS folder).
 */
@Composable
fun DbExportScreen(
    state: ExportState,
    copies: List<ExportCopy>?,
    now: Long,
    dialog: DbExportDialog?,
    onDialog: (DbExportDialog?) -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    copiesRead: Boolean = true,
    locale: Locale = Locale.getDefault(),
    zone: ZoneId = ZoneId.systemDefault()
) {
    val running = state is ExportState.Running
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(DbExportTags.SCREEN),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        WarningCard()
        Button(
            onClick = { onDialog(DbExportDialog.EXPORT) },
            enabled = !running,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag(DbExportTags.EXPORT)
        ) {
            Icon(Icons.Filled.SaveAlt, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.kusi_db_export_button), style = MaterialTheme.typography.titleMedium)
        }
        Text(stringResource(R.string.kusi_db_export_loop_note), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (state != ExportState.Idle) StatusLine(state, now, locale)
        Copies(copies, copiesRead, running, onDialog, locale, zone)
        Text(stringResource(R.string.kusi_db_export_whatif), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    when (dialog) {
        DbExportDialog.EXPORT -> Question(
            title = stringResource(R.string.kusi_db_export_confirm_title),
            text = stringResource(R.string.kusi_db_export_confirm_text),
            confirm = stringResource(R.string.kusi_db_export_confirm_ok),
            onConfirm = { onDialog(null); onExport() },
            onDismiss = { onDialog(null) }
        )

        DbExportDialog.DELETE -> Question(
            title = stringResource(R.string.kusi_db_export_delete_title),
            text = stringResource(R.string.kusi_db_export_delete_text, copies?.size ?: 0),
            confirm = stringResource(R.string.kusi_db_export_delete_ok),
            onConfirm = { onDialog(null); onDelete() },
            onDismiss = { onDialog(null) }
        )

        null                  -> Unit
    }
}

@Composable
private fun WarningCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer),
        modifier = Modifier.fillMaxWidth().testTag(DbExportTags.WARNING)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.HealthAndSafety, contentDescription = null, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(R.string.kusi_db_export_warning_title), style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() }
                )
            }
            listOf(
                stringResource(R.string.kusi_db_export_warning_what),
                stringResource(R.string.kusi_db_export_warning_where),
                stringResource(R.string.kusi_db_export_warning_never),
                stringResource(R.string.kusi_db_export_warning_keep, ExportNames.KEEP)
            ).forEach { line ->
                Row {
                    Text("•", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(16.dp))
                    Text(line, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun StatusLine(state: ExportState, now: Long, locale: Locale) {
    val failed = state is ExportState.Failed
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (failed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (failed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
        ),
        modifier = Modifier.fillMaxWidth().testTag(DbExportTags.STATUS).semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state is ExportState.Running) {
                val pct = state.percent
                if (pct == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth())
            }
            Row(verticalAlignment = Alignment.Top) {
                when (state) {
                    is ExportState.Done, is ExportState.Deleted -> Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    is ExportState.Failed                       -> Icon(Icons.Filled.ErrorOutline, contentDescription = null, modifier = Modifier.size(22.dp))
                    else                                        -> Unit
                }
                if (state !is ExportState.Running) Spacer(Modifier.width(10.dp))
                Column {
                    Text(statusText(state, now, locale), style = MaterialTheme.typography.bodyLarge)
                    if (state is ExportState.Done) {
                        Text(stringResource(R.string.kusi_db_export_done_id, state.id), style = MaterialTheme.typography.bodyMedium)
                        if (state.removed > 0) Text(stringResource(R.string.kusi_db_export_done_removed, state.removed), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

/** The one line for [state] */
@Composable
fun statusText(state: ExportState, now: Long, locale: Locale): String = when (state) {
    ExportState.Idle         -> ""
    is ExportState.Running   -> {
        val elapsed = stringResource(R.string.kusi_db_export_seconds, ((now - state.startedAt).coerceAtLeast(0) / 1000).toInt())
        when (state.step) {
            Step.CHECKING     -> stringResource(R.string.kusi_db_export_step_checking)
            Step.COPYING      -> stringResource(R.string.kusi_db_export_step_copying, elapsed)
            Step.VERIFYING    -> stringResource(R.string.kusi_db_export_step_verifying, elapsed)
            Step.SAVING       -> stringResource(R.string.kusi_db_export_step_saving, state.percent ?: 0)
            Step.READING_BACK -> stringResource(R.string.kusi_db_export_step_reading_back, state.percent ?: 0)
            Step.DELETING     -> stringResource(R.string.kusi_db_export_step_deleting)
        }
    }

    is ExportState.Done      -> stringResource(R.string.kusi_db_export_done, state.fileName, sizeText(state.bytes, locale), stringResource(R.string.kusi_db_export_seconds, state.seconds.toInt()))
    is ExportState.Deleted   -> stringResource(R.string.kusi_db_export_deleted, state.count)
    is ExportState.Failed    -> when (state.reason) {
        Reason.NO_FOLDER           -> stringResource(R.string.kusi_db_export_fail_no_folder)
        Reason.NO_DATABASE         -> stringResource(R.string.kusi_db_export_fail_no_database)
        Reason.STARTUP_MAINTENANCE -> stringResource(R.string.kusi_db_export_fail_startup)
        Reason.BOLUS               -> stringResource(R.string.kusi_db_export_fail_bolus)
        Reason.LOW_SPACE           -> stringResource(R.string.kusi_db_export_fail_space, sizeText(state.needBytes, locale), sizeText(state.freeBytes, locale))
        Reason.SCHEMA              -> stringResource(R.string.kusi_db_export_fail_schema, state.foundSchema?.toString() ?: "?", state.expectedSchema?.toString() ?: "?")
        Reason.NOT_WAL             -> stringResource(R.string.kusi_db_export_fail_not_wal)
        Reason.COPY                -> stringResource(R.string.kusi_db_export_fail_copy, state.detail ?: "?")
        Reason.CHECK               -> stringResource(R.string.kusi_db_export_fail_check, state.detail ?: "?")
        Reason.WRITE               -> stringResource(R.string.kusi_db_export_fail_write, state.detail ?: "?")
    }
}

@Composable
private fun Copies(copies: List<ExportCopy>?, read: Boolean, running: Boolean, onDialog: (DbExportDialog?) -> Unit, locale: Locale, zone: ZoneId) {
    Column(Modifier.fillMaxWidth().testTag(DbExportTags.COPIES), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.kusi_db_export_copies_title), style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() }
        )
        when {
            !read             -> Text(stringResource(R.string.kusi_db_export_copies_reading), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            copies == null    -> Text(stringResource(R.string.kusi_db_export_copies_no_folder), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            copies.isEmpty()  -> Text(stringResource(R.string.kusi_db_export_copies_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else              -> {
                val dates = remember(locale, zone) { dateFormat(locale, zone) }
                copies.forEach { c ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) {}.testTag(DbExportTags.copy(c.name)), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Description, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(c.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(R.string.kusi_db_export_copy_sub, sizeText(c.bytes, locale), dates.format(Instant.ofEpochMilli(c.modified))),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = { onDialog(DbExportDialog.DELETE) },
                    enabled = !running,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(DbExportTags.DELETE)
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.kusi_db_export_delete))
                }
            }
        }
    }
}

private fun dateFormat(locale: Locale, zone: ZoneId): DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale).withZone(zone)

@Composable
private fun Question(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.HealthAndSafety, contentDescription = null) },
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm, modifier = Modifier.testTag(DbExportTags.CONFIRM)) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.testTag(DbExportTags.DISMISS)) { Text(stringResource(R.string.kusi_db_export_cancel)) } }
    )
}

/** "512 MB", "12,3 MB" (the locale's decimal separator) */
@Composable
fun sizeText(bytes: Long, locale: Locale): String = stringResource(R.string.kusi_db_export_size_mb, sizeNumber(bytes, locale))

fun sizeNumber(bytes: Long, locale: Locale): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 100) String.format(locale, "%.0f", mb) else String.format(locale, "%.1f", mb)
}
