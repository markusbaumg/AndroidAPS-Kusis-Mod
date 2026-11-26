package app.aaps.implementation.kusi

import app.aaps.implementation.maintenance.PeriodicMaintenance
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Kusi: guards the two small log edits in this module. Both are one-line changes in upstream
 * files, so a merge of a new port version can take them back without a conflict anyone notices.
 */
class KusiLogHooksTest {

    /**
     * The settings export logs the keys it leaves out. Those are the secrets and device state
     * (cloud tokens, client pairing keys), so the value must not be in the line.
     */
    @Test
    fun `the settings export does not log the values of keys it leaves out`() {
        val source = File("src/androidMain/kotlin/app/aaps/implementation/maintenance/ImportExportPrefsImpl.kt").readText()
        val line = source.lineSequence().single { it.contains("\"Not exportable key:") }

        assertThat(line).contains("\$key")
        assertThat(line).doesNotContain("\$value")
    }

    /**
     * Hourly archives (logback.xml in :app), 7 days. MaintenanceImpl.deleteLogs keeps one file less
     * than asked, so this is 7 * 24 + 1 to match maxHistory there.
     */
    @Test
    fun `the log file count kept is 7 days of hourly archives`() {
        assertThat(PeriodicMaintenance.KEEP_LOG_FILES - 1).isEqualTo(7 * 24)
        val logback = File("../app/src/main/assets/logback.xml").readText()
        assertThat(logback).contains("<maxHistory>${PeriodicMaintenance.KEEP_LOG_FILES - 1}</maxHistory>")
    }
}
