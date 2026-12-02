package app.aaps.kusi.dbexport

/** KUSI: db-export. The one line the screen shows: what runs now, or how the last export ended (in memory only) */
sealed interface ExportState {

    data object Idle : ExportState

    data class Running(
        val step: Step,
        val startedAt: Long,
        /** 0..100 while the copy is written to or read back from the AAPS folder, else null */
        val percent: Int? = null
    ) : ExportState

    data class Done(
        val fileName: String,
        val bytes: Long,
        /** the first 12 characters of the copy's sha256: the id `whatif import` prints for it */
        val id: String,
        val seconds: Long,
        /** older copies and left-over part files the export removed */
        val removed: Int
    ) : ExportState

    data class Failed(
        val reason: Reason,
        val detail: String? = null,
        val needBytes: Long = 0,
        val freeBytes: Long = 0,
        val foundSchema: Int? = null,
        val expectedSchema: Int? = null
    ) : ExportState

    /** "Delete copies" ended */
    data class Deleted(val count: Int) : ExportState

    enum class Step { CHECKING, COPYING, VERIFYING, SAVING, READING_BACK, DELETING }

    enum class Reason {

        /** no AAPS folder chosen, or its permission is gone */
        NO_FOLDER,
        NO_DATABASE,

        /** the monthly startup VACUUM runs (its crash marker is set) */
        STARTUP_MAINTENANCE,

        /** a bolus (or SMB) is being given or waits in the queue */
        BOLUS,
        LOW_SPACE,

        /** the database's schema is not this build's: Room has not opened or not finished migrating it */
        SCHEMA,
        NOT_WAL,
        COPY,
        CHECK,
        WRITE
    }
}
