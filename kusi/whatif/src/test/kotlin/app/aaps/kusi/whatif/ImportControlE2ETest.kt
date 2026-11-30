package app.aaps.kusi.whatif

import app.aaps.kusi.whatif.cli.Cli
import app.aaps.kusi.whatif.control.Verdict
import app.aaps.kusi.whatif.golden.SyntheticExport
import app.aaps.kusi.whatif.golden.SyntheticLoops
import app.aaps.kusi.whatif.input.EraKind
import app.aaps.kusi.whatif.input.InputFlag
import app.aaps.kusi.whatif.input.SourceItem
import app.aaps.kusi.whatif.input.TimeRange
import app.aaps.kusi.whatif.input.db.Db
import app.aaps.kusi.whatif.input.db.DbExportSource
import app.aaps.kusi.whatif.input.db.ExportImporter
import app.aaps.kusi.whatif.input.db.ExportStore
import app.aaps.kusi.whatif.input.db.ImportException
import app.aaps.kusi.whatif.pipeline.Pipeline
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermissions
import java.time.ZoneId
import kotlin.io.path.readBytes
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Synthetic v36 and v32 databases -> import -> control (DESIGN 3.2, 6). */
class ImportControlE2ETest {

    private val dir: Path = Files.createTempDirectory("whatif-e2e")

    @AfterTest
    fun cleanup() {
        dir.toFile().deleteRecursively()
    }

    private fun writeDb(name: String, schema: Int, start: Long = SyntheticLoops.START, n: Int = 32): Path {
        val rows = SyntheticExport.rows(SyntheticLoops.generate(n, seed = schema.toLong(), start = start))
        return dir.resolve(name).also { SyntheticExport.write(it, schema, rows) }
    }

    @Test
    fun importThenControlAgreesOnEveryGatedColumn() {
        val store = ExportStore(dir.resolve("home"))
        val v36 = ExportImporter(store).import(writeDb("v36.db", 36))
        val v32 = ExportImporter(store).import(writeDb("v32.db", 32, start = SyntheticLoops.START - 86_400_000L))
        assertEquals(36, v36.manifest.userVersion)
        assertEquals(32, v36.manifest.rows)
        assertEquals(0, v36.manifest.legacyRows)
        assertEquals(32, v32.manifest.userVersion)
        assertEquals(32, v32.manifest.legacyRows)
        assertTrue(v36.manifest.eras.keys.single().startsWith("SAME_CODE"))
        assertTrue(v32.manifest.eras.keys.single().startsWith("CROSS_VERSION"))
        // private store: folders 700, files 600, no path in the manifest
        assertEquals("rwx------", PosixFilePermissions.toString(Files.getPosixFilePermissions(store.exportDir(v36.manifest.id))))
        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(store.database(v36.manifest.id))))
        assertFalse(String(store.manifestFile(v36.manifest.id).readBytes()).contains(dir.toString()))
        // the same file again is recognised
        assertTrue(ExportImporter(store).import(dir.resolve("v36.db")).alreadyImported)

        // the control replay as `whatif control` runs it: no variants, the temp target boundaries of the exports
        val source = DbExportSource(store)
        val gate = Pipeline(ZoneId.systemDefault(), null, 1, source.tempTargetBoundaries(TimeRange())).run(source, TimeRange()).gate
        val same = gate.eras.getValue(EraKind.SAME_CODE)
        val cross = gate.eras.getValue(EraKind.CROSS_VERSION)
        assertEquals(32, same.rows)
        assertEquals(32, cross.rows)
        assertEquals(32, cross.legacyPatched)
        assertEquals(0, same.legacyPatched)
        for (s in listOf(same, cross)) {
            assertEquals(0, s.skipped + s.engineErrors, s.format())
            assertTrue(s.gated().isNotEmpty() && s.gated().values.all { it.equal == it.total }, s.format())
            assertTrue(s.pass)
        }
        assertEquals(Verdict.PASS, gate.verdict)
    }

    @Test
    fun overlappingExportsAreMergedAndConflictsFlagged() {
        val store = ExportStore(dir.resolve("home"))
        val a = writeDb("a.db", 36, n = 20)
        ExportImporter(store).import(a)
        // a second export with the same loops plus 4 later ones: the overlap is kept once
        val rowsB = SyntheticExport.rows(SyntheticLoops.generate(24, seed = 36L))
        SyntheticExport.write(dir.resolve("b.db"), 36, rowsB)
        ExportImporter(store).import(dir.resolve("b.db"))
        val items = DbExportSource(store).toList()
        assertEquals(24, items.size)
        assertTrue(items.zipWithNext().all { (x, y) -> x.key.timestamp < y.key.timestamp })
        assertTrue(items.none { it is SourceItem.Loop && InputFlag.CONFLICT in it.input.flags })
        // a third export with different content at the same timestamps: flagged CONFLICT
        val rowsC = SyntheticExport.rows(SyntheticLoops.generate(4, seed = 99L))
        SyntheticExport.write(dir.resolve("c.db"), 36, rowsC)
        ExportImporter(store).import(dir.resolve("c.db"))
        val merged = DbExportSource(store).toList()
        assertEquals(24, merged.size)
        assertEquals(4, merged.count { it is SourceItem.Loop && InputFlag.CONFLICT in it.input.flags })
    }

    /** Review 2, item 12: the export with the newest rows wins a merge whatever the import order; a broken manifest is named, not silently dropped. */
    @Test
    fun manifestsAreOrderedByTheirNewestRowAndBrokenOnesAreNamed() {
        val home = dir.resolve("home")
        val store = ExportStore(home)
        val newer = ExportImporter(store).import(writeDb("newer.db", 36, n = 8)).manifest
        val older = ExportImporter(store).import(writeDb("older.db", 36, start = SyntheticLoops.START - 86_400_000L, n = 8)).manifest
        assertTrue(older.importedAt >= newer.importedAt)
        assertEquals(listOf(older.id, newer.id), store.manifests().map { it.id })
        assertEquals(listOf(older.id, newer.id), DbExportSource(store).manifests.map { it.id })
        assertTrue(store.unreadable().isEmpty())

        store.manifestFile(newer.id).toFile().writeText("{ not json")
        Files.createDirectories(store.exportDir("not-an-export"))
        assertEquals(listOf(older.id), store.manifests().map { it.id })
        assertEquals(listOf(ExportStore.OTHER_FOLDER, newer.id).sorted(), store.unreadable())
        val buf = ByteArrayOutputStream()
        assertEquals(0, Cli.run(arrayOf("info", "--home", home.toString()), PrintStream(buf), PrintStream(ByteArrayOutputStream())))
        val text = buf.toString()
        assertTrue(text.contains("warning: export ${newer.id} has no readable manifest.json and is left out (whatif forget ${newer.id}"), text)
        assertTrue(text.contains("a folder that is not an export"), text)
        assertFalse(text.contains("not-an-export"), text)
    }

    @Test
    fun aTarIsReadWithoutExtractingAnythingElse() {
        val db = writeDb("plain.db", 36, n = 4)
        val tar = dir.resolve("export.tar")
        TarWriter(tar).use { t ->
            t.add("shared_prefs/secret.xml", "<pod-keys/>".toByteArray())
            t.add("data/data/info.nightscout.androidaps/databases/androidaps.db", db.readBytes(), longName = true)
            t.add("files/other.bin", ByteArray(700) { 1 })
        }
        val store = ExportStore(dir.resolve("home"))
        val m = ExportImporter(store).import(tar).manifest
        assertEquals(4, m.rows)
        // the export id is the sha256 of the whole tar, skipped entries included
        val sha = java.security.MessageDigest.getInstance("SHA-256").digest(tar.readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals(sha, m.sha256)
        assertEquals(sha.take(12), m.id)
        val files = Files.list(store.exportDir(m.id)).use { s -> s.map { it.fileName.toString() }.toList() }.toSet()
        assertEquals(setOf("androidaps.db", "manifest.json"), files)
    }

    @Test
    fun unknownSchemaAndBrokenFilesAreInputErrors() {
        val store = ExportStore(dir.resolve("home"))
        val db = writeDb("v99.db", 36, n = 2)
        Db.open(db).use { it.exec("PRAGMA user_version = 35") }
        val e = assertFailsWith<ImportException> { ExportImporter(store).import(db) }
        assertTrue(e.message!!.contains("schema 35 unknown"))
        val junk = dir.resolve("junk.db").also { Files.write(it, ByteArray(4096) { 7 }) }
        assertFailsWith<ImportException> { ExportImporter(store).import(junk) }
        assertTrue(store.manifests().isEmpty())
    }

    @Test
    fun cliImportInfoControlForget() {
        val home = dir.resolve("clihome").toString()
        val db = writeDb("cli.db", 36, n = 16).toString()
        fun cli(vararg a: String): Pair<Int, String> {
            val buf = ByteArrayOutputStream()
            val code = Cli.run(arrayOf(*a, "--home", home), PrintStream(buf), PrintStream(ByteArrayOutputStream()))
            return code to buf.toString()
        }
        assertEquals(0, cli("import", db).first)
        assertTrue(cli("info").second.contains("16 loops"))
        val (code, text) = cli("control", "--allow-dirty")
        assertEquals(0, code, text)
        assertTrue(text.contains("SAME_CODE 16 rows: PASS"), text)
        val id = ExportStore(Path.of(home)).manifests().single().id
        assertEquals(0, cli("forget", id).first)
        assertEquals(4, cli("control", "--allow-dirty").first)
        assertEquals(2, cli("bogus").first)
        assertEquals(2, cli("run", "x.yaml").first)
    }
}
