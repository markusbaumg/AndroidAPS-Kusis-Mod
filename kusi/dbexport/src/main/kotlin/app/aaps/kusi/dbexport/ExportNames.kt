package app.aaps.kusi.dbexport

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * KUSI: db-export. The names of the copies in the AAPS folder (`exports/androidaps-2026-12-02_013012.db`) and which
 * of them a new export removes. Only names of exactly this form are ever listed, pruned or deleted, so the other files
 * of `exports` (settings, CSV, watch faces) are never touched.
 */
object ExportNames {

    /** The copies kept after an export, the new one included: it and the one before */
    const val KEEP = 2

    private const val PREFIX = "androidaps-"
    private const val SUFFIX = ".db"
    private const val PART = ".part"
    private val STAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss")
    private val COPY = Regex("""androidaps-\d{4}-\d{2}-\d{2}_\d{6}\.db""")
    private val PARTIAL = Regex("""androidaps-\d{4}-\d{2}-\d{2}_\d{6}\.db\.part""")

    /** `androidaps-2026-12-02_013012.db`, local time */
    fun fileName(now: Long, zone: ZoneId): String = PREFIX + STAMP.format(Instant.ofEpochMilli(now).atZone(zone)) + SUFFIX

    /** the name while the file is written; renamed to [final] once it is complete and checked */
    fun partName(final: String): String = final + PART

    fun isCopy(name: String): Boolean = COPY.matches(name)

    /** a copy that was being written when AAPS stopped */
    fun isPart(name: String): Boolean = PARTIAL.matches(name)

    /** The copies, newest first (the time stamp sorts as text) */
    fun copies(names: Collection<String>): List<String> = names.filter(::isCopy).sortedDescending()

    /** What a successful export removes: every copy after the newest [keep], and every left-over part file */
    fun toPrune(names: Collection<String>, keep: Int = KEEP): List<String> =
        copies(names).drop(keep) + names.filter(::isPart).sorted()

    /** Everything "Delete copies" removes */
    fun toDelete(names: Collection<String>): List<String> = copies(names) + names.filter(::isPart).sorted()
}
