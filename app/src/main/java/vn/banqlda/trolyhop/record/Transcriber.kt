package vn.banqlda.trolyhop.record

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import vn.banqlda.trolyhop.asr.AsrEngine
import vn.banqlda.trolyhop.asr.TinyAsr
import vn.banqlda.trolyhop.data.MeetingStore
import vn.banqlda.trolyhop.data.Segment
import kotlin.coroutines.coroutineContext

/** Chép lời kỹ cả file (lượt toàn ngữ cảnh, beam 4). Báo tiến độ 0..1. */
object Transcriber {
    class Result(val segments: List<Segment>, val audioSec: Float, val workSec: Float)

    suspend fun run(ctx: Context, uri: Uri, title: String, onProgress: (Float) -> Unit): Result {
        val models = AsrEngine.ensureLoaded(ctx)
        val total = AudioDecoder.duration(ctx, uri).coerceAtLeast(1f)
        return withContext(AsrEngine.dispatcher) {
            val t0 = System.nanoTime()
            val f = TinyAsr.fileNew(models, AsrEngine.LANG, 4)
            val segs = ArrayList<Segment>()
            var pushed = 0L
            try {
                TinyAsr.fileContext(f, title, MeetingStore.dictionaryForAsr(ctx))
                fun drain() {
                    while (true) {
                        val js = TinyAsr.fileNext(f) ?: break
                        val a = JSONArray(js)
                        for (i in 0 until a.length()) {
                            val o = a.getJSONObject(i)
                            val text = o.optString("text").trim()
                            if (text.isNotEmpty()) segs += Segment(o.optDouble("start").toFloat(), o.optDouble("end").toFloat(), vn.banqlda.trolyhop.data.LocTu.sach(text))
                        }
                    }
                }
                AudioDecoder.decode(ctx, uri) { chunk ->
                    TinyAsr.filePush(f, chunk, chunk.size)
                    pushed += chunk.size
                    drain()
                    onProgress((pushed / 16000f / total).coerceAtMost(0.99f))
                    true
                }
                coroutineContext.ensureActive()
                TinyAsr.fileFinish(f)
                drain()
            } finally { TinyAsr.fileFree(f) }
            onProgress(1f)
            Result(segs, pushed / 16000f, (System.nanoTime() - t0) / 1e9f)
        }
    }
}
