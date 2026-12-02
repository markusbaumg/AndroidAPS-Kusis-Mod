package app.aaps.kusi.dbexport

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** One file in the export folder */
data class ExportCopy(val name: String, val bytes: Long, val modified: Long)

/**
 * KUSI: db-export. The `exports` folder inside the AAPS folder, by file name. The app's one is [SafExportFolder]
 * (the folder the owner chose in Maintenance, through the storage access framework); tests use [FileExportFolder].
 * No method shares, sends or opens anything outside this folder.
 */
interface ExportFolder {

    fun list(): List<ExportCopy>

    /** Creates an empty file; returns the name it really got, or null */
    fun create(name: String): String?
    fun output(name: String): OutputStream
    fun input(name: String): InputStream
    fun rename(from: String, to: String): Boolean
    fun delete(name: String): Boolean
}

/** The AAPS folder's `exports` (FileListProvider.ensureExportDirExists) */
class SafExportFolder(private val context: Context, private val dir: DocumentFile) : ExportFolder {

    private fun find(name: String): DocumentFile = dir.findFile(name)?.takeIf { it.isFile } ?: throw IOException("not found: $name")

    override fun list(): List<ExportCopy> =
        dir.listFiles().filter { it.isFile }.mapNotNull { f -> f.name?.let { ExportCopy(it, f.length(), f.lastModified()) } }

    // octet-stream: the provider keeps the name as given and adds no extension
    override fun create(name: String): String? = dir.createFile("application/octet-stream", name)?.name

    override fun output(name: String): OutputStream =
        context.contentResolver.openOutputStream(find(name).uri, "wt") ?: throw IOException("cannot write $name")

    override fun input(name: String): InputStream =
        context.contentResolver.openInputStream(find(name).uri) ?: throw IOException("cannot read $name")

    override fun rename(from: String, to: String): Boolean = find(from).renameTo(to)

    override fun delete(name: String): Boolean = dir.findFile(name)?.delete() ?: false
}

/** A plain directory, for tests */
class FileExportFolder(private val dir: File) : ExportFolder {

    override fun list(): List<ExportCopy> =
        dir.listFiles()?.filter { it.isFile }?.map { ExportCopy(it.name, it.length(), it.lastModified()) } ?: emptyList()

    override fun create(name: String): String? {
        val f = File(dir, name)
        return if (f.createNewFile()) name else null
    }

    override fun output(name: String): OutputStream = File(dir, name).outputStream()
    override fun input(name: String): InputStream = File(dir, name).inputStream()
    override fun rename(from: String, to: String): Boolean = File(dir, from).renameTo(File(dir, to))
    override fun delete(name: String): Boolean = File(dir, name).delete()
}
