package app.aaps.kusi.whatif.input.db

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One versionChanges row (gitRemote is dropped). */
@Serializable
data class VersionChange(val timestamp: Long, val versionCode: Int, val versionName: String, val commitHash: String? = null)

/**
 * `manifest.json` of one imported export (DESIGN 3.2 step 7). It holds no file path: only counts, the time
 * range, the builds and when it was imported.
 */
@Serializable
data class Manifest(
    val id: String,
    val sha256: String,
    val userVersion: Int,
    val rows: Long,
    val legacyRows: Long,
    val firstTimestamp: Long? = null,
    val lastTimestamp: Long? = null,
    /** Rows per build era label, e.g. "CROSS_VERSION 3.4.2.6" -> 17150. */
    val eras: Map<String, Long> = emptyMap(),
    val versionChanges: List<VersionChange> = emptyList(),
    val importedAt: Long,
    /** The tool that imported it (engine commit). */
    val importedBy: String
) {

    companion object {

        val json = Json { prettyPrint = true; encodeDefaults = true; ignoreUnknownKeys = true }
    }
}
