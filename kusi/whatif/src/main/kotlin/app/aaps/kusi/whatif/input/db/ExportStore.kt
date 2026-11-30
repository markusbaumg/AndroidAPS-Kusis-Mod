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
    fun manifestFile(id: String): Path = exportDir(id).resolve(MANIFEST)

    fun ensure() {
        privateDir(home)
        privateDir(exports)
    }

    fun manifests(): List<Manifest> =
        if (!exports.isDirectory()) emptyList()
        else exports.listDirectoryEntries().filter { it.resolve(MANIFEST).exists() }.mapNotNull { dir ->
            runCatching { Manifest.json.decodeFromString(Manifest.serializer(), dir.resolve(MANIFEST).readText()) }.getOrNull()
        }.sortedBy { it.importedAt }

    fun manifest(id: String): Manifest? = manifests().firstOrNull { it.id == id }

    /** Deletes one imported export. */
    fun forget(id: String): Boolean {
        require(id.matches(Regex("[0-9a-f]{12}"))) { "not an export id: $id" }
        val dir = exportDir(id)
        if (!dir.isDirectory()) return false
        dir.toFile().deleteRecursively()
        return true
    }

    companion object {

        const val DB_NAME = "androidaps.db"
        const val MANIFEST = "manifest.json"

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
