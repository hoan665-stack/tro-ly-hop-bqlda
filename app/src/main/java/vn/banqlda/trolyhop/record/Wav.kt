package vn.banqlda.trolyhop.record

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** WAV 16 kHz, mono, 16 bit. Cập nhật phần đầu định kỳ để file luôn mở được, kể cả khi máy tắt đột ngột. */
class WavWriter(file: File) : AutoCloseable {
    private val raf = RandomAccessFile(file, "rw")
    var samples = 0L
        private set

    init { raf.setLength(0); raf.write(header(0)) }

    fun write(pcm: ShortArray, n: Int) {
        val b = ByteBuffer.allocate(n * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until n) b.putShort(pcm[i])
        raf.write(b.array())
        samples += n
    }

    fun flushHeader() {
        val pos = raf.filePointer
        raf.seek(0); raf.write(header(samples)); raf.seek(pos)
        raf.fd.sync()
    }

    override fun close() { flushHeader(); raf.close() }

    companion object {
        const val RATE = 16000
        fun header(samples: Long): ByteArray {
            val data = samples * 2
            return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray()); putInt((36 + data).toInt()); put("WAVE".toByteArray())
                put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1); putInt(RATE); putInt(RATE * 2); putShort(2); putShort(16)
                put("data".toByteArray()); putInt(data.toInt())
            }.array()
        }
    }
}
