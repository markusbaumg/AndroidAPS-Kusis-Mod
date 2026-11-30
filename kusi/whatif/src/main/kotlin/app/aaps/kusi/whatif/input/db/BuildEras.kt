package app.aaps.kusi.whatif.input.db

import app.aaps.kusi.whatif.input.BuildEra
import app.aaps.kusi.whatif.input.EraKind

/**
 * Which phone build wrote a row (DESIGN 3.2, build eras): the newest versionChanges row at or before the row.
 *
 * - SAME_CODE: its commit matches a prefix in dosing-equivalent-builds.txt (verified to have the engine's
 *   dosing code, `checkDosingEquivalence`);
 * - CROSS_VERSION: versionName starts with "3." (the AAPS 3.4 fork, AutoISF 3.2.0), and every legacy row;
 * - UNKNOWN_BUILD: anything else (gated like SAME_CODE, with a banner).
 */
class BuildEras(changes: List<VersionChange>, private val equivalent: List<String>) {

    private val sorted = changes.sortedBy { it.timestamp }

    fun at(timestamp: Long, legacy: Boolean): BuildEra {
        val vc = sorted.lastOrNull { it.timestamp <= timestamp }
        val commit = vc?.commitHash?.trim()?.lowercase()?.ifEmpty { null }
        val kind = when {
            legacy                                   -> EraKind.CROSS_VERSION
            vc == null                               -> EraKind.UNKNOWN_BUILD
            vc.versionName.startsWith("3.")          -> EraKind.CROSS_VERSION
            commit != null && isEquivalent(commit)   -> EraKind.SAME_CODE
            else                                     -> EraKind.UNKNOWN_BUILD
        }
        return BuildEra(kind, vc?.versionName, vc?.versionCode, commit)
    }

    /** The shorter of the two hashes is a prefix of the longer, with at least 7 characters. */
    private fun isEquivalent(commit: String): Boolean = equivalent.any { e ->
        val a = e.lowercase()
        minOf(a.length, commit.length) >= 7 && (a.startsWith(commit) || commit.startsWith(a))
    }

    companion object {

        const val RESOURCE = "/whatif/dosing-equivalent-builds.txt"

        /** The commit prefixes of dosing-equivalent-builds.txt (first word of each line, comments dropped). */
        fun equivalentBuilds(): List<String> =
            (BuildEras::class.java.getResourceAsStream(RESOURCE) ?: error("missing $RESOURCE")).bufferedReader().use { r ->
                r.readLines().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }.map { it.split(Regex("\\s+"))[0] }
            }

        fun readVersionChanges(db: Db): List<VersionChange> =
            if (!db.tableExists("versionChanges")) emptyList()
            else db.query("SELECT timestamp, versionCode, versionName, commitHash FROM versionChanges ORDER BY timestamp, id") {
                VersionChange(it.getLong(0), it.getLong(1).toInt(), it.getText(2), if (it.isNull(3)) null else it.getText(3))
            }
    }
}
