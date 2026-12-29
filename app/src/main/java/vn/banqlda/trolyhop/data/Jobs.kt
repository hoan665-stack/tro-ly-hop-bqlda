package vn.banqlda.trolyhop.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import vn.banqlda.trolyhop.App
import vn.banqlda.trolyhop.ai.GeminiAi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import vn.banqlda.trolyhop.record.AudioDecoder
import vn.banqlda.trolyhop.record.Transcriber
import java.io.File
import java.util.UUID

/** Việc chép lời một file (nhập file có sẵn, hoặc chép lại kỹ bản ghi). */
data class JobState(val meetingId: String = "", val running: Boolean = false, val progress: Float = 0f, val result: String? = null, val error: String? = null)

object Jobs {
    private val _state = MutableStateFlow(JobState())
    val state: StateFlow<JobState> = _state
    private var job: Job? = null

    /** Chép file ghi âm anh chọn: tạo cuộc họp ngay, sao chép file vào máy và chép lời ở nền. Trả id cuộc họp. */
    fun importFile(ctx: Context, uri: Uri, title: String, type: String): String {
        val app = ctx.applicationContext
        val id = UUID.randomUUID().toString()
        val name = app.contentResolver.getType(uri)?.substringAfter('/')?.let { "ghi-am.${ext(it)}" } ?: "ghi-am.m4a"
        MeetingStore.save(Meeting(id, title, type, System.currentTimeMillis(), 0f, name, emptyList(), emptyList()))
        _state.value = JobState(id, running = true)
        App.scope.launch {
            try {
                val dest = File(MeetingStore.dir(id), name)
                app.contentResolver.openInputStream(uri)!!.use { i -> dest.outputStream().use { i.copyTo(it, 1 shl 16) } }
                val dur = runCatching { AudioDecoder.duration(app, Uri.fromFile(dest)) }.getOrDefault(0f)
                MeetingStore.get(id)?.let { MeetingStore.save(it.copy(durationSec = dur)) }
                _state.value = JobState()
                transcribe(app, id)
            } catch (t: Throwable) {
                _state.value = JobState(id, error = "Không đọc được file: ${t.message}")
            }
        }
        return id
    }

    /** Chép lời kỹ cả file của cuộc họp (giữ các dấu Kết luận, Giao việc đã bấm). */
    fun transcribe(ctx: Context, id: String) {
        if (_state.value.running) return
        val m = MeetingStore.get(id) ?: return
        _state.value = JobState(id, running = true)
        job = App.scope.launch {
            try {
                val r = Transcriber.run(ctx.applicationContext, Uri.fromFile(MeetingStore.audio(m)), m.title) { p -> _state.value = _state.value.copy(progress = p) }
                val cur = MeetingStore.get(id) ?: m
                MeetingStore.save(cur.copy(segments = Meeting.applyMarkers(r.segments, cur.markers), durationSec = r.audioSec))
                val speed = if (r.workSec > 0) r.audioSec / r.workSec else 0f
                _state.value = JobState(id, result = "Chép xong ${Meeting.fmt(r.audioSec)} ghi âm trong ${Meeting.fmt(r.workSec)}, nhanh gấp %.0f lần thời gian thực".format(speed))
            } catch (t: Throwable) {
                _state.value = JobState(id, error = "Chưa chép được: ${t.message}")
            }
        }
    }

    fun clear() { if (!_state.value.running) _state.value = JobState() }

    private fun ext(sub: String) = when {
        sub.contains("mpeg") || sub.contains("mp3") -> "mp3"
        sub.contains("wav") -> "wav"
        sub.contains("ogg") -> "ogg"
        sub.contains("amr") -> "amr"
        sub.contains("aac") -> "aac"
        else -> "m4a"
    }

    // ---- Soạn biên bản bằng Gemini ----
    data class AiState(val meetingId: String = "", val running: Boolean = false, val error: String? = null, val note: String? = null)
    private val _ai = MutableStateFlow(AiState())
    val ai: StateFlow<AiState> = _ai

    fun composeMinutes(ctx: Context, id: String) {
        if (_ai.value.running) return
        val m = MeetingStore.get(id) ?: return
        val s = AppSettings(ctx)
        val key = s.apiKey
        if (key.isBlank()) { _ai.value = AiState(id, error = "Chưa có khóa Gemini. Anh vào Cài đặt nhập khóa trước."); return }
        if (m.segments.isEmpty()) { _ai.value = AiState(id, error = "Chưa có lời thoại để soạn."); return }
        _ai.value = AiState(id, running = true)
        App.scope.launch {
            try {
                val r = withContext(Dispatchers.IO) { GeminiAi.compose(key, s.model, m, MeetingStore.dictionaryForAsr(ctx), s.chuTri, s.thuKy) }
                Minutes.save(id, Minutes.build(m, r.json, s))
                _ai.value = AiState(id, note = "Đã soạn bằng ${r.model}. Anh đọc lại, sửa trực tiếp trên tờ biên bản.")
            } catch (t: Throwable) {
                _ai.value = AiState(id, error = t.message ?: "Chưa soạn được")
            }
        }
    }
}
