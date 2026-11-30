package app.aaps.kusi.whatif.input.db

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readText

/**
 * The tool's private data folder (DESIGN 7.1, 7.4): `--home`, else `$WHATIF_HOME`, else
 * `~/.local/share/whatif-autoisf`. Folders are mode 700, files 600. Never inside the repository.
 *
 *   exports/<id>/androidaps.db (+ -wal, -shm), manifest.json
 *   reports/<yyyyMMdd-HHmmss>-<cmd>/
 */
class ExportStore(val home: Path) {

    val exports: Path get() = home.resolve("exports")
    val reports: Path get() = home.resolve("reports")

    fun exportDir(id: String): Path = exports.resolve(id)
    fun database(id: String): Path = exportDir(id).resolve(DB_NAME)

    /** Test seam: only the tests read a manifest file directly; the tool reads them through [manifests]. */
    fun manifestFile(id: String): Path = exportDir(id).resolve(MANIFEST)

    fun ensure() {
        privateDir(home)
        privateDir(exports)
    }

    /**
     * The readable manifests, oldest data first: by the export's newest row, then by import time. A merge lets the later
     * export win a conflict, so the export with the newest rows wins, whatever order they were imported in.
     */
    fun manifests(): List<Manifest> =
        if (!exports.isDirectory()) emptyList()
        else exports.listDirectoryEntries().filter { it.resolve(MANIFEST).exists() }.mapNotNull { dir -> read(dir) }
            .sortedWith(compareBy<Manifest>({ it.lastTimestamp ?: Long.MIN_VALUE }, { it.importedAt }, { it.id }))

    /**
     * Folders under exports/ that [manifests] leaves out: a manifest.json that cannot be read, or none at all (an import
     * that stopped half way). Only folder names that look like an export id are named; the tool prints a warning for each.
     */
    fun unreadable(): List<String> =
        if (!exports.isDirectory()) emptyList()
        else exports.listDirectoryEntries().filter { it.isDirectory() && !it.fileName.toString().startsWith(".") && read(it) == null }
            .map { it.fileName.toString() }.map { if (it.matches(ID)) it else OTHER_FOLDER }.sorted()

    private fun read(dir: Path): Manifest? {
        val f = dir.resolve(MANIFEST)
        if (!f.exists()) return null
        return runCatching { Manifest.json.decodeFromString(Manifest.serializer(), f.readText()) }.getOrNull()
    }

    fun manifest(id: String): Manifest? = manifests().firstOrNull { it.id == id }

    /** Deletes one imported export. */
    fun forget(id: String): Boolean {
        require(id.matches(ID)) { "not an export id: $id" }
        val dir = exportDir(id)
        if (!dir.isDirectory()) return false
        dir.toFile().deleteRecursively()
        return true
    }

    companion object {

        const val DB_NAME = "androidaps.db"
        const val MANIFEST = "manifest.json"

        /** What [unreadable] lists for a folder whose name is not an export id (the name itself is not shown). */
        const val OTHER_FOLDER = "(a folder with another name)"
        private val ID = Regex("[0-9a-f]{12}")

        fun defaultHome(env: Map<String, String> = System.getenv()): Path =
            env["WHATIF_HOME"]?.takeIf { it.isNotBlank() }?.let { Path.of(it) }
                ?: Path.of(System.getProperty("user.home"), ".local", "share", "whatif-autoisf")

        private val DIR_700 = PosixFilePermissions.fromString("rwx------")
        private val FILE_600 = PosixFilePermissions.fromString("rw-------")

        fun privateDir(p: Path): Path {
            Files.createDirectories(p)
            runCatching { Files.setPosixFilePermissions(p, DIR_700) }
            return p
        }

        fun privateFile(p: Path): Path {
            runCatching { Files.setPosixFilePermissions(p, FILE_600) }
            return p
        }
    }
}
