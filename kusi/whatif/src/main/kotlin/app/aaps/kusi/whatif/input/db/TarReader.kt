package app.aaps.kusi.whatif.input.db

import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets

/**
 * A minimal reader for the ustar / GNU tar the export route makes (DESIGN 3.2): it walks the headers and
 * hands each regular file entry to [select]; entries it does not select are skipped without being written
 * anywhere. GNU long names ('L') and pax headers ('x', path=) are understood; nothing else is needed.
 */
object TarReader {

    private const val BLOCK = 512

    class Entry(val name: String, val size: Long)

    /** [select] returns the stream to copy the entry into (closed after the entry), or null to skip it. */
    fun read(input: InputStream, select: (Entry) -> OutputStream?) {
        val header = ByteArray(BLOCK)
        var longName: String? = null
        var paxPath: String? = null
        while (true) {
            if (!readBlock(input, header)) return
            if (header.all { it.toInt() == 0 }) return // end of archive
            val size = octal(header, 124, 12)
            val type = header[156].toInt().toChar()
            val rawName = run {
                val prefix = text(header, 345, 155)
                val name = text(header, 0, 100)
                if (prefix.isNotEmpty() && String(header, 257, 5, StandardCharsets.ISO_8859_1) == "ustar") "$prefix/$name" else name
            }
            when (type) {
                'L' -> longName = String(readData(input, size), StandardCharsets.UTF_8).trimEnd('\u0000')
                'x' -> paxPath = paxPath(readData(input, size))
                'g' -> skip(input, size)
                '0', '\u0000', '7' -> {
                    val name = (paxPath ?: longName ?: rawName).removePrefix("./")
                    longName = null; paxPath = null
                    val out = select(Entry(name, size))
                    if (out == null) skip(input, size) else out.use { copy(input, it, size) }
                }

                else -> {
                    longName = null; paxPath = null
                    skip(input, size)
                }
            }
        }
    }

    private fun readBlock(input: InputStream, b: ByteArray): Boolean {
        var off = 0
        while (off < b.size) {
            val n = input.read(b, off, b.size - off)
            if (n < 0) {
                if (off == 0) return false
                throw EOFException("truncated tar header")
            }
            off += n
        }
        return true
    }

    private fun padded(size: Long) = (size + BLOCK - 1) / BLOCK * BLOCK

    private fun readData(input: InputStream, size: Long): ByteArray {
        require(size <= 1_000_000) { "tar metadata entry too large ($size bytes)" }
        val data = input.readNBytes(size.toInt())
        if (data.size.toLong() != size) throw EOFException("truncated tar entry")
        skipFully(input, padded(size) - size)
        return data
    }

    private fun skip(input: InputStream, size: Long) = skipFully(input, padded(size))

    /** Reads (not skips) so that a digest stream wrapped around [input] sees every byte of the archive. */
    private fun skipFully(input: InputStream, n: Long) {
        val buf = ByteArray(1 shl 16)
        var left = n
        while (left > 0) {
            val r = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
            if (r < 0) throw EOFException("truncated tar entry")
            left -= r
        }
    }

    private fun copy(input: InputStream, out: OutputStream, size: Long) {
        val buf = ByteArray(1 shl 16)
        var left = size
        while (left > 0) {
            val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
            if (n < 0) throw EOFException("truncated tar entry")
            out.write(buf, 0, n)
            left -= n
        }
        skipFully(input, padded(size) - size)
    }

    private fun text(b: ByteArray, off: Int, len: Int): String {
        var end = off
        while (end < off + len && b[end].toInt() != 0) end++
        return String(b, off, end - off, StandardCharsets.UTF_8)
    }

    private fun octal(b: ByteArray, off: Int, len: Int): Long {
        if (b[off].toInt() and 0x80 != 0) { // GNU base-256 for large files
            var v = 0L
            for (i in off + 1 until off + len) v = (v shl 8) or (b[i].toLong() and 0xff)
            return v
        }
        val s = text(b, off, len).trim()
        return if (s.isEmpty()) 0L else s.toLong(8)
    }

    /** pax records: "<len> key=value\n". */
    private fun paxPath(data: ByteArray): String? {
        val s = String(data, StandardCharsets.UTF_8)
        var i = 0
        var path: String? = null
        while (i < s.length) {
            val sp = s.indexOf(' ', i)
            if (sp < 0) break
            val len = s.substring(i, sp).toIntOrNull() ?: break
            val rec = s.substring(sp + 1, minOf(s.length, i + len)).trimEnd('\n')
            if (rec.startsWith("path=")) path = rec.removePrefix("path=")
            i += len
        }
        return path
    }
}
