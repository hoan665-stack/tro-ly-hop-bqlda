package vn.banqlda.trolyhop.record

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder

/** Giải mã file ghi âm (m4a, mp3, wav, ogg, amr...) thành âm thanh 16 kHz mono, đưa ra từng đoạn. */
object AudioDecoder {
    class Info(val durationSec: Float)

    fun duration(ctx: Context, uri: Uri): Float {
        val ex = MediaExtractor(); ex.setDataSource(ctx, uri, null)
        try {
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true && f.containsKey(MediaFormat.KEY_DURATION))
                    return f.getLong(MediaFormat.KEY_DURATION) / 1e6f
            }
        } finally { ex.release() }
        return 0f
    }

    /** onChunk nhận mảng float 16 kHz; trả false để dừng. */
    fun decode(ctx: Context, uri: Uri, onChunk: (FloatArray) -> Boolean) {
        val ex = MediaExtractor(); ex.setDataSource(ctx, uri, null)
        var track = -1
        for (i in 0 until ex.trackCount) if (ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { track = i; break }
        require(track >= 0) { "File không có âm thanh" }
        ex.selectTrack(track)
        val inFmt = ex.getTrackFormat(track)
        val codec = MediaCodec.createDecoderByType(inFmt.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(inFmt, null, null, 0); codec.start()
        var rate = inFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var ch = inFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var isFloat = false
        val rs = Resampler()
        val info = MediaCodec.BufferInfo()
        var inDone = false; var outDone = false; var go = true
        try {
            while (!outDone && go) {
                if (!inDone) {
                    val ii = codec.dequeueInputBuffer(10_000)
                    if (ii >= 0) {
                        val n = ex.readSampleData(codec.getInputBuffer(ii)!!, 0)
                        if (n < 0) { codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inDone = true }
                        else { codec.queueInputBuffer(ii, 0, n, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val oi = codec.dequeueOutputBuffer(info, 10_000)
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = codec.outputFormat
                    rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    isFloat = f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                } else if (oi >= 0) {
                    val buf = codec.getOutputBuffer(oi)!!.order(ByteOrder.LITTLE_ENDIAN)
                    buf.position(info.offset); buf.limit(info.offset + info.size)
                    val frames = if (isFloat) info.size / 4 / ch else info.size / 2 / ch
                    val mono = FloatArray(frames)
                    if (isFloat) { val fb = buf.asFloatBuffer(); for (i in 0 until frames) { var s = 0f; for (c in 0 until ch) s += fb.get(); mono[i] = s / ch } }
                    else { val sb = buf.asShortBuffer(); for (i in 0 until frames) { var s = 0f; for (c in 0 until ch) s += sb.get() / 32768f; mono[i] = s / ch } }
                    codec.releaseOutputBuffer(oi, false)
                    val out = rs.process(mono, rate)
                    if (out.isNotEmpty()) go = onChunk(out)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outDone = true
                }
            }
        } finally { codec.stop(); codec.release(); ex.release() }
    }

    /** Đổi tần số mẫu về 16 kHz: nội suy tuyến tính, lọc thấp đơn giản khi hạ tần số. */
    class Resampler {
        private var pos = 1.0
        private var prev = 0f
        private var lp = 0f
        fun process(x: FloatArray, rate: Int): FloatArray {
            if (rate == 16000 || x.isEmpty()) return x
            val step = rate / 16000.0
            val k = (1.0 / step).toFloat().coerceIn(0.05f, 1f)
            val y = FloatArray(x.size + 1)
            y[0] = prev
            for (i in x.indices) { lp += k * (x[i] - lp); y[i + 1] = if (step > 1.5) lp else x[i] }
            val out = FloatArray(((y.size - pos) / step).toInt() + 2)
            var n = 0
            while (pos.toInt() + 1 < y.size && n < out.size) {
                val i = pos.toInt(); val fr = (pos - i).toFloat()
                out[n++] = y[i] + (y[i + 1] - y[i]) * fr
                pos += step
            }
            pos -= x.size
            prev = y[y.size - 1]
            return out.copyOf(n)
        }
    }
}
