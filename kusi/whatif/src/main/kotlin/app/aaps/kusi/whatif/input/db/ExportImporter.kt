package app.aaps.kusi.whatif.input.db

import app.aaps.kusi.whatif.BuildInfo
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.DigestInputStream
import java.security.MessageDigest
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.io.path.writeText

/** An input error (exit code 4): unreadable export, integrity check, unknown schema. */
class ImportException(message: String) : Exception(message)

/**
 * `whatif import` (DESIGN 3.2): copies the phone database of a `.tar`, a folder or a single `.db` into the
 * private store, verifies it and writes the manifest. The source is never opened by SQLite (it would write
 * `-shm` next to it); only the private copy is.
 */
class ExportImporter(private val store: ExportStore) {

    class Result(val manifest: Manifest, val alreadyImported: Boolean)

    fun import(source: Path): Result {
        if (!source.exists()) throw ImportException("not found: ${source.name}")
        store.ensure()
        val tmp = ExportStore.privateDir(store.exports.resolve(".import-${ProcessHandle.current().pid()}-${System.nanoTime()}"))
        try {
            val sha = when {
                source.isDirectory()                     -> copyFromDir(source, tmp)
                isTar(source)                            -> copyFromTar(source, tmp)
                source.isRegularFile()                   -> copyFile(source, tmp.resolve(ExportStore.DB_NAME), MessageDigest.getInstance("SHA-256")).let { hex(it.digest()) }
                else                                     -> throw ImportException("not a tar, folder or database: ${source.name}")
            }
            val id = sha.take(12)
            store.manifest(id)?.let { return Result(it, alreadyImported = true) }
            val manifest = verify(tmp.resolve(ExportStore.DB_NAME), id, sha)
            tmp.resolve(ExportStore.MANIFEST).writeText(Manifest.json.encodeToString(Manifest.serializer(), manifest))
            ExportStore.privateFile(tmp.resolve(ExportStore.MANIFEST))
            val target = store.exportDir(id)
            if (target.exists()) target.toFile().deleteRecursively()
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE)
            return Result(manifest, alreadyImported = false)
        } finally {
            if (tmp.exists()) tmp.toFile().deleteRecursively()
        }
    }

    private fun isTar(p: Path): Boolean {
        if (!p.isRegularFile()) return false
        Files.newInputStream(p).use { s ->
            val b = s.readNBytes(262)
            return b.size >= 262 && String(b, 257, 5, Charsets.ISO_8859_1) == "ustar"
        }
    }

    /** sha256 over the tar; only databases/androidaps.db, -wal and -shm are written. */
    private fun copyFromTar(tar: Path, dir: Path): String {
        val md = MessageDigest.getInstance("SHA-256")
        val found = mutableSetOf<String>()
        DigestInputStream(Files.newInputStream(tar).buffered(1 shl 16), md).use { input ->
            TarReader.read(input) { e ->
                val target = DB_FILES.firstOrNull { e.name == "databases/$it" || e.name.endsWith("/databases/$it") }
                if (target == null || target in found) null
                else {
                    found += target
                    privateOut(dir.resolve(target))
                }
            }
            // digest the rest of the archive (padding after the end marker)
            input.transferTo(OutputStream.nullOutputStream())
        }
        if (ExportStore.DB_NAME !in found) throw ImportException("the tar holds no databases/androidaps.db")
        return hex(md.digest())
    }

    /** A folder with databases/androidaps.db or androidaps.db; sha256 over the db, -wal and -shm in this order. */
    private fun copyFromDir(src: Path, dir: Path): String {
        val base = listOf(src.resolve("databases"), src).firstOrNull { it.resolve(ExportStore.DB_NAME).isRegularFile() }
            ?: throw ImportException("the folder holds no androidaps.db")
        val md = MessageDigest.getInstance("SHA-256")
        for (f in DB_FILES) {
            val s = base.resolve(f)
            if (s.isRegularFile()) copyFile(s, dir.resolve(f), md)
        }
        return hex(md.digest())
    }

    private fun copyFile(src: Path, dst: Path, md: MessageDigest): MessageDigest {
        DigestInputStream(Files.newInputStream(src), md).use { input -> privateOut(dst).use { input.transferTo(it) } }
        return md
    }

    private fun privateOut(p: Path): OutputStream {
        val out = Files.newOutputStream(p)
        ExportStore.privateFile(p)
        return out.buffered(1 shl 16)
    }

    /** Steps 3-7: open the copy (checkpoints the WAL), integrity, schema, columns, manifest. */
    private fun verify(dbFile: Path, id: String, sha: String): Manifest {
        val header = Files.newInputStream(dbFile).use { it.readNBytes(16) }
        if (String(header, 0, minOf(15, header.size), Charsets.ISO_8859_1) != "SQLite format 3") throw ImportException("androidaps.db is not an SQLite database")
        Db.open(dbFile).use { db ->
            val integrity = db.scalarText("PRAGMA integrity_check")
            if (integrity != "ok") throw ImportException("integrity_check failed: ${integrity?.take(120)}")
            val userVersion = (db.scalarLong("PRAGMA user_version") ?: 0L).toInt()
            if (userVersion !in SUPPORTED_SCHEMAS) throw ImportException("schema $userVersion unknown; supported ${SUPPORTED_SCHEMAS.joinToString()}")
            if (!db.tableExists("apsResults")) throw ImportException("no apsResults table")
            val missing = ApsResultReader.REQUIRED_COLUMNS - db.columns("apsResults").toSet()
            if (missing.isNotEmpty()) throw ImportException("apsResults lacks ${missing.joinToString()}")
            val changes = BuildEras.readVersionChanges(db)
            val eras = BuildEras(changes, BuildEras.equivalentBuilds())
            val counts = LinkedHashMap<String, Long>()
            var rows = 0L
            var legacyRows = 0L
            db.forEach(
                "SELECT timestamp, (instr(resultJson, '\"runningAutoIsf\"') > 0 OR instr(resultJson, '\"runningDynamicIsf\"') = 0) FROM apsResults " +
                    "WHERE algorithm = 'AUTO_ISF' AND isValid = 1 AND referenceId IS NULL ORDER BY timestamp"
            ) { st ->
                rows++
                val legacy = st.getLong(1) != 0L
                if (legacy) legacyRows++
                val era = eras.at(st.getLong(0), legacy)
                val label = "${era.kind} ${era.versionName ?: "?"}"
                counts[label] = (counts[label] ?: 0L) + 1
            }
            val range = ApsResultReader.range(db)
            return Manifest(
                id = id, sha256 = sha, userVersion = userVersion, rows = rows, legacyRows = legacyRows, firstTimestamp = range?.first, lastTimestamp = range?.second,
                eras = counts, versionChanges = changes, importedAt = System.currentTimeMillis(), importedBy = BuildInfo.ENGINE_COMMIT
            )
        }
    }

    companion object {

        val SUPPORTED_SCHEMAS = listOf(32, 36)
        val DB_FILES = listOf(ExportStore.DB_NAME, "${ExportStore.DB_NAME}-wal", "${ExportStore.DB_NAME}-shm")

        fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

    }
}
