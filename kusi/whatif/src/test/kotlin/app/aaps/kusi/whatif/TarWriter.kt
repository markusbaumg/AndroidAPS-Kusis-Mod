package app.aaps.kusi.whatif

import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path

/** A minimal ustar writer for tests (GNU 'L' long names on request). */
class TarWriter(path: Path) : AutoCloseable {

    private val out: OutputStream = Files.newOutputStream(path).buffered()

    fun add(name: String, data: ByteArray, longName: Boolean = false) {
        if (longName) {
            val n = (name + "\u0000").toByteArray()
            header("././@LongLink", n.size.toLong(), 'L')
            write(n)
            header(name.takeLast(99), data.size.toLong(), '0')
        } else header(name, data.size.toLong(), '0')
        write(data)
    }

    private fun write(data: ByteArray) {
        out.write(data)
        val pad = (512 - data.size % 512) % 512
        out.write(ByteArray(pad))
    }

    private fun header(name: String, size: Long, type: Char) {
        val h = ByteArray(512)
        fun put(off: Int, s: String) = s.toByteArray().copyInto(h, off)
        put(0, name.take(100))
        put(100, "0000644\u0000")
        put(108, "0000000\u0000")
        put(116, "0000000\u0000")
        put(124, String.format("%011o", size) + "\u0000")
        put(136, "00000000000\u0000")
        for (i in 148 until 156) h[i] = ' '.code.toByte()
        h[156] = type.code.toByte()
        put(257, "ustar\u0000")
        put(263, "00")
        val sum = h.sumOf { it.toInt() and 0xff }
        put(148, String.format("%06o", sum) + "\u0000 ")
        out.write(h)
    }

    override fun close() {
        out.write(ByteArray(1024))
        out.close()
    }
}
