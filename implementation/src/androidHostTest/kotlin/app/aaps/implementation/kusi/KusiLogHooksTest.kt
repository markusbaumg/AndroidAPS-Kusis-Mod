package app.aaps.implementation.kusi

import app.aaps.implementation.maintenance.PeriodicMaintenance
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Kusi: guards the small log edit in this module. It is a one-line change in an upstream
 * file, so a merge of a new port version can take it back without a conflict anyone notices.
 */
class KusiLogHooksTest {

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
