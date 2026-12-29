package vn.banqlda.trolyhop.asr

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream

data class Word(val text: String, val start: Float, val end: Float)

sealed interface AsrEvent {
    data class Commit(val words: List<Word>) : AsrEvent
    data class Partial(val text: String) : AsrEvent
}

sealed interface EngineState {
    data object Idle : EngineState
    data class Preparing(val message: String) : EngineState
    data class Ready(val bigCores: Int) : EngineState
    data class Failed(val message: String) : EngineState
}

/** Một luồng riêng, ghim vào nhân lớn, giữ mô hình tiếng Việt (nạp một lần). */
object AsrEngine {
    const val LANG = "vi"
    val dispatcher: CoroutineDispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(r, "tinyasr").apply { priority = Thread.MAX_PRIORITY }
    }.asCoroutineDispatcher()

    private val _state = MutableStateFlow<EngineState>(EngineState.Idle)
    val state: StateFlow<EngineState> = _state
    @Volatile var models: Long = 0L
        private set

    /** Giải nén mô hình (lần đầu) và nạp. Gọi lại an toàn. */
    suspend fun ensureLoaded(ctx: Context): Long = withContext(dispatcher) {
        if (models != 0L) return@withContext models
        try {
            _state.value = EngineState.Preparing("Đang chuẩn bị mô hình tiếng Việt (chỉ lần đầu)")
            val dir = File(ctx.filesDir, "models").apply { mkdirs() }
            val asr = unpack(ctx, "models/vi.tzf", File(dir, "vi.tzf"))
            val vad = unpack(ctx, "models/silero_vad.onnx", File(dir, "silero_vad.onnx"))
            val big = TinyAsr.pinBigCores()
            _state.value = EngineState.Preparing("Đang nạp mô hình")
            models = TinyAsr.load(asr.path, vad.path, if (big > 0) big.coerceAtMost(4) else 2)
            _state.value = EngineState.Ready(big)
        } catch (t: Throwable) {
            _state.value = EngineState.Failed(t.message ?: t.toString())
            throw t
        }
        models
    }

    /** Chép mô hình từ APK ra máy (lần đầu). Công cụ dựng APK tự giải nén file .gz trong assets, nên thử cả hai tên. */
    private fun unpack(ctx: Context, asset: String, out: File): File {
        val stamp = File(out.path + ".ok")
        if (out.exists() && stamp.exists()) return out
        val tmp = File(out.path + ".tmp")
        val plain = runCatching { ctx.assets.open(asset) }.getOrNull()
        val input = plain ?: GZIPInputStream(ctx.assets.open("$asset.gz"), 1 shl 16)
        input.use { i -> tmp.outputStream().use { i.copyTo(it, 1 shl 16) } }
        tmp.renameTo(out)
        stamp.writeText("1")
        return out
    }

    fun parseEvents(json: String?): List<AsrEvent> {
        if (json.isNullOrBlank()) return emptyList()
        val arr = JSONArray(json)
        val out = ArrayList<AsrEvent>()
        for (i in 0 until arr.length()) {
            val e = arr.getJSONObject(i)
            when (e.optString("type")) {
                "commit", "replace" -> out += AsrEvent.Commit(words(e.optJSONArray("words")))
                "partial" -> {
                    val w = words(e.optJSONArray("open")) + words(e.optJSONArray("tail"))
                    out += AsrEvent.Partial(w.joinToString(" ") { it.text })
                }
            }
        }
        return out
    }

    fun words(a: JSONArray?): List<Word> {
        if (a == null) return emptyList()
        return (0 until a.length()).map { val o = a.getJSONObject(it); Word(o.optString("text"), o.optDouble("start").toFloat(), o.optDouble("end").toFloat()) }
    }
}
