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
    data class AiState(val meetingId: String = "", val running: Boolean = false, val error: String? = null, val note: String? = null, val stage: String = "", val progress: Float = -1f, val startedAt: Long = System.currentTimeMillis(), val run: Int = 0)
    private val _ai = MutableStateFlow(AiState())
    @Volatile private var aiRun = 0
    /** Hủy lượt soạn đang chạy: kết quả về sau (nếu có) sẽ bị bỏ qua. */
    fun cancelAi() { if (_ai.value.running) { aiRun++; _ai.value = AiState(_ai.value.meetingId, note = "Đã hủy. File ghi âm vẫn còn, anh có thể bấm làm lại.") } }
    val ai: StateFlow<AiState> = _ai

    fun composeMinutes(ctx: Context, id: String) {
        if (_ai.value.running) return
        val m = MeetingStore.get(id) ?: return
        val s = AppSettings(ctx)
        val key = s.apiKey
        if (s.khongGuiRaNgoai) { _ai.value = AiState(id, error = KHONG_GUI); return }
        if (key.isBlank()) { _ai.value = AiState(id, error = "Chưa có khóa Gemini. Anh vào Cài đặt nhập khóa trước."); return }
        if (m.segments.isEmpty()) { _ai.value = AiState(id, error = "Chưa có lời thoại để soạn."); return }
        _ai.value = AiState(id, running = true)
        val my = ++aiRun
        GeminiAi.batDauLuot()
        App.scope.launch {
            try {
                val r = withContext(Dispatchers.IO) { GeminiAi.withModel(key, s.model, { if (it != s.model) s.model = it }) { md -> GeminiAi.compose(key, md, m, MeetingStore.dictionaryForAsr(ctx), s.chuTri, s.thuKy, s.thanhPhanList().joinToString("; ")) } }
                if (my != aiRun) return@launch
                Minutes.save(id, Minutes.build(m, r.json, s))
                if (my == aiRun) _ai.value = AiState(id, note = "Đã soạn bằng ${r.model}. Anh đọc lại, sửa trực tiếp trên tờ biên bản.")
            } catch (t: Throwable) {
                if (my == aiRun) _ai.value = AiState(id, error = loiMang(t, ctx) ?: t.message ?: "Chưa soạn được")
            } finally { GeminiAi.thaMang() }
        }
    }

    /** File AAC nén của cuộc họp (dùng để gửi Gemini và tải về). Nén nếu chưa có. */
    fun compressed(ctx: Context, m: Meeting, onProgress: (Float) -> Unit = {}): File {
        val out = File(MeetingStore.dir(m.id), "ghi-am-nen.aac")
        val src = MeetingStore.audio(m)
        if (!out.exists() || out.lastModified() < src.lastModified()) vn.banqlda.trolyhop.record.AacEncoder.encode(ctx.applicationContext, src, out, m.durationSec, onProgress)
        return out
    }

    /**
     * Gemini nghe lại toàn bộ file ghi âm: nén, gửi lên, gỡ băng tách người nói, rồi soạn biên bản.
     * Lời thoại chép trực tiếp trên máy được giữ lại trong loi-thoai-truc-tiep.json.
     */
    fun geminiFromAudio(ctx: Context, id: String) {
        if (_ai.value.running) return
        val m = MeetingStore.get(id) ?: return
        val app = ctx.applicationContext
        val s = AppSettings(app)
        val key = s.apiKey
        if (s.khongGuiRaNgoai) { blankMinutes(app, id); return }
        if (key.isBlank()) { _ai.value = AiState(id, error = "Chưa có khóa Gemini. Anh vào Cài đặt nhập khóa trước."); return }
        if (!MeetingStore.audio(m).exists()) { composeMinutes(ctx, id); return }
        _ai.value = AiState(id, running = true, stage = "Đang nén file ghi âm", progress = 0f)
        val my = ++aiRun
        GeminiAi.batDauLuot()
        App.scope.launch {
            var up: GeminiAi.Uploaded? = null
            try {
                val f = withContext(Dispatchers.IO) { compressed(app, m) { p -> if (my == aiRun) _ai.value = _ai.value.copy(progress = p) } }
                if (my == aiRun) _ai.value = _ai.value.copy(stage = "Đang gửi file ghi âm lên Gemini (${f.length() / 1_048_576 + 1} MB)", progress = 0f)
                up = withContext(Dispatchers.IO) { GeminiAi.upload(key, f, "audio/aac", m.title.take(60)) { p -> if (my == aiRun) _ai.value = _ai.value.copy(progress = p) } }

                if (my == aiRun) _ai.value = _ai.value.copy(stage = "Gemini đang nghe lại và gỡ băng, tách người nói", progress = -1f)
                var model = s.model
                val t = withContext(Dispatchers.IO) { GeminiAi.withModel(key, s.model, { model = it; if (it != s.model) s.model = it }) { md -> GeminiAi.transcribe(key, md, up!!, m, MeetingStore.dictionaryForAsr(app), m.durationSec) } }
                val cur = MeetingStore.get(id) ?: m
                val backup = File(MeetingStore.dir(id), "loi-thoai-truc-tiep.json")
                if (!cur.diarized && !backup.exists()) backup.writeText(cur.toJson().toString())
                val named = cur.copy(segments = Meeting.applyMarkers(t.segments, cur.markers), diarized = true, speakers = t.names + cur.speakers.filterKeys { k -> t.segments.any { it.speaker == k } })
                if (my != aiRun) return@launch
                MeetingStore.save(named)
                if (my == aiRun) _ai.value = _ai.value.copy(stage = "Gemini đang soạn biên bản")
                val r = withContext(Dispatchers.IO) { GeminiAi.withModel(key, model, { if (it != s.model) s.model = it }) { md -> GeminiAi.compose(key, md, named, MeetingStore.dictionaryForAsr(app), s.chuTri, s.thuKy, s.thanhPhanList().joinToString("; ")) } }
                if (my != aiRun) return@launch
                Minutes.save(id, Minutes.build(named, r.json, s))
                if (my == aiRun) _ai.value = AiState(id, note = "Gemini đã gỡ băng, tách ${named.speakerLabels().size} người nói và soạn biên bản. Anh bấm vào tên người nói ở thẻ Lời thoại để đổi tên thật.")
            } catch (t: Throwable) {
                if (my == aiRun) _ai.value = AiState(id, error = loiMang(t, ctx) ?: t.message ?: "Chưa xử lý được")
            } finally {
                up?.let { u -> withContext(Dispatchers.IO) { GeminiAi.deleteFile(key, u.name) } }
                GeminiAi.thaMang()
            }
        }
    }

    /** Lỗi mạng đổi sang lời dễ hiểu; file ghi âm vẫn còn, có thể làm lại hoặc lập biên bản trên máy. */
    /** Điện thoại có mạng thật (đã kiểm tra ra được internet) hay không. */
    private fun coMang(ctx: Context): Boolean = runCatching {
        val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java)
        val nc = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) && nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }.getOrDefault(true)

    private fun loiMang(t: Throwable, ctx: Context): String? {
        val ketNoi = t is java.net.UnknownHostException || t is java.net.ConnectException || t is java.net.NoRouteToHostException || t is java.net.SocketException
        val dut = t is java.net.SocketTimeoutException || t is javax.net.ssl.SSLException || t is java.io.InterruptedIOException
        if (!ketNoi && !dut) return null
        val chiTiet = " (Chi tiết: ${t.javaClass.simpleName}: ${t.message ?: ""})"
        if (t is java.net.UnknownHostException) when (GeminiAi.daThu4G) {
            false -> return "Mạng Wi-Fi đang dùng không tới được máy chủ Google: điện thoại không tra được địa chỉ máy chủ (lỗi DNS). Thường do Wi-Fi đó chặn dịch vụ Google, hoặc Wi-Fi không ra được internet. App đã thử chuyển sang 4G nhưng dữ liệu di động đang tắt hoặc không có sóng. Anh tắt Wi-Fi, bật dữ liệu di động rồi bấm lại. File ghi âm vẫn còn nguyên.$chiTiet"
            true -> return "Cả Wi-Fi và 4G đều không tra được địa chỉ máy chủ Google (lỗi DNS). Thường do DNS riêng tư, VPN hoặc ứng dụng chặn quảng cáo đang chặn tên miền của Google. Anh vào Cài đặt điện thoại, mục Kết nối, Cài đặt kết nối khác, DNS riêng tư, chọn Tự động; tắt VPN hoặc app chặn quảng cáo (nếu có) rồi bấm lại. File ghi âm vẫn còn nguyên.$chiTiet"
            null -> {}
        }
        if (!coMang(ctx)) return "Điện thoại chưa có mạng internet nên chưa kết nối được Gemini. Anh bật Wi-Fi hoặc dữ liệu di động rồi bấm lại. File ghi âm vẫn còn nguyên. Không có mạng thì có thể bật Không gửi ra ngoài trong Cài đặt để lập biên bản trên máy.$chiTiet"
        if (dut) return "Kết nối tới Gemini bị ngắt giữa chừng, app đã thử lại 3 lần. Anh bấm lại khi sóng ổn định hơn. File ghi âm vẫn còn nguyên.$chiTiet"
        return "Điện thoại đang có mạng nhưng không kết nối được máy chủ Google, app đã thử lại 3 lần. Thường do: Wi-Fi cơ quan chặn dịch vụ Google; app bị chế độ tiết kiệm pin chặn mạng khi chạy nền; hoặc mạng đang chuyển giữa Wi-Fi và 4G. Anh thử: tắt Wi-Fi để dùng 4G rồi bấm lại; trong Cài đặt điện thoại, mục Pin của app chọn Không hạn chế. File ghi âm vẫn còn nguyên.$chiTiet"
    }

    private const val KHONG_GUI = "Đang bật Không gửi ra ngoài trong Cài đặt, nên app không gửi cho Gemini. Anh bấm Lập biên bản trên máy."

    /** Biên bản theo mẫu NĐ 30 với thông tin đầu văn bản, chỗ trống để thư ký tự điền; không gửi gì ra ngoài. */
    fun blankMinutes(ctx: Context, id: String) {
        val m = MeetingStore.get(id) ?: return
        // Tách ngay trên máy: thành phần, chủ trì ở phần giới thiệu; kết luận, giao việc ở phần kết luận cuối buổi
        val ai = LocalExtract.extract(m)
        val kl = ai.optJSONArray("ket_luan") ?: org.json.JSONArray()
        Minutes.save(id, Minutes.build(m, ai, AppSettings(ctx.applicationContext)))
        _ai.value = AiState(id, note = "Đã lập biên bản từ lời thoại trên máy" + (if (kl.length() > 0) ", tìm được ${kl.length()} nội dung kết luận, giao việc" else "") + ". Anh điền vào các chỗ đỏ trên tờ biên bản.")
    }

    /** Đổi nhãn người nói thành tên thật, cả trong lời thoại và biên bản. */
    fun renameSpeaker(id: String, label: String, name: String) {
        val m = MeetingStore.get(id) ?: return
        val old = m.speakerName(label)
        val nn = name.trim()
        MeetingStore.save(m.copy(speakers = m.speakers + (label to nn)))
        Minutes.load(id)?.let { Minutes.save(id, it.rename(old, nn.ifBlank { label })) }
    }
}
