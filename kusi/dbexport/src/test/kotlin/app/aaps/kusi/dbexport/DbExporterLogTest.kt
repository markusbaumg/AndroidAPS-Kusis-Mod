package app.aaps.kusi.dbexport

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** KUSI: db-export. The log lines name no path or document URI, whatever SQLite or the storage provider put in a message. */
class DbExporterLogTest {

    @Test
    fun `paths and document URIs are replaced, our own words are kept`() {
        assertThat(DbExporter.noPaths("unable to open database file: /data/user/0/info.nightscout.androidaps/no_backup/kusi_db_export/androidaps-2026-12-02_013012.db"))
            .isEqualTo("unable to open database file: <path>")
        assertThat(DbExporter.noPaths("Failed to rename content://com.android.externalstorage.documents/tree/primary%3ADocuments%2FAAPS/document/x (ENOSPC)"))
            .isEqualTo("Failed to rename <path> (ENOSPC)")
        assertThat(DbExporter.noPaths("cannot create androidaps-2026-12-02_013012.db.part in AAPS/exports"))
            .isEqualTo("cannot create androidaps-2026-12-02_013012.db.part in AAPS/exports")
        assertThat(DbExporter.noPaths("schema 35, expected 36")).isEqualTo("schema 35, expected 36")
        assertThat(DbExporter.noPaths(null)).isEmpty()
    }
}
