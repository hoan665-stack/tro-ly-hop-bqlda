package vn.banqlda.trolyhop.record

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.net.Uri
import java.io.File
import java.io.FileOutputStream

/** Nén file ghi âm sang AAC (luồng ADTS, .aac) 16 kHz một kênh 32 kbps: khoảng 14 MB mỗi giờ, để gửi Gemini và tải về. */
object AacEncoder {
    private const val RATE = 16000

    fun encode(ctx: Context, input: File, out: File, totalSec: Float, onProgress: (Float) -> Unit) {
        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 32000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        codec.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); codec.start()
        val info = MediaCodec.BufferInfo()
        var samples = 0L
        val tmp = File(out.path + ".tmp")
        var xong = false
        FileOutputStream(tmp).use { os ->
            fun drain(wait: Long): Boolean {
                if (xong) return true
                while (true) {
                    val i = codec.dequeueOutputBuffer(info, wait)
                    if (i < 0) return false
                    val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0) {
                        val b = codec.getOutputBuffer(i)!!; b.position(info.offset); b.limit(info.offset + info.size)
                        val data = ByteArray(info.size); b.get(data)
                        os.write(adts(info.size + 7)); os.write(data)
                    }
                    codec.releaseOutputBuffer(i, false)
                    if (eos) { xong = true; return true }
                }
            }
            fun feed(pcm: ShortArray, n: Int, end: Boolean) {
                var off = 0
                var eosQueued = false
                // lặp đến khi đưa hết dữ liệu, và nếu là cuối thì đến khi đã gửi được dấu kết thúc
                while (off < n || (end && !eosQueued)) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i < 0) { drain(0); continue }
                    val buf = codec.getInputBuffer(i)!!; buf.clear()
                    val take = minOf(n - off, buf.remaining() / 2)
                    for (k in 0 until take) buf.putShort(pcm[off + k])
                    off += take
                    val last = end && off >= n
                    codec.queueInputBuffer(i, 0, take * 2, samples * 1_000_000L / RATE, if (last) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    if (last) eosQueued = true
                    samples += take
                    drain(0)
                }
            }
            AudioDecoder.decode(ctx, Uri.fromFile(input)) { f ->
                val s = ShortArray(f.size) { (f[it].coerceIn(-1f, 1f) * 32767f).toInt().toShort() }
                feed(s, s.size, false)
                if (totalSec > 0) onProgress((samples / RATE.toFloat() / totalSec).coerceIn(0f, 1f))
                true
            }
            feed(ShortArray(0), 0, true)
            val han = System.currentTimeMillis() + 60_000
            while (!drain(10_000)) { if (System.currentTimeMillis() > han) throw IllegalStateException("Nén file ghi âm quá lâu, anh thử lại") }
        }
        codec.stop(); codec.release()
        tmp.renameTo(out)
    }

    // Phần đầu ADTS: AAC LC, 16 kHz (chỉ số 8), một kênh
    private fun adts(len: Int): ByteArray {
        val profile = 2; val freq = 8; val ch = 1
        return byteArrayOf(
            0xFF.toByte(), 0xF1.toByte(),
            (((profile - 1) shl 6) + (freq shl 2) + (ch shr 2)).toByte(),
            (((ch and 3) shl 6) + (len shr 11)).toByte(),
            ((len and 0x7FF) shr 3).toByte(),
            (((len and 7) shl 5) + 0x1F).toByte(),
            0xFC.toByte(),
        )
    }
}
