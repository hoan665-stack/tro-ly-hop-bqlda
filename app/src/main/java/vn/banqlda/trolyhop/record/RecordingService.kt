package vn.banqlda.trolyhop.record

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.banqlda.trolyhop.MainActivity
import vn.banqlda.trolyhop.R
import vn.banqlda.trolyhop.asr.AsrEngine
import vn.banqlda.trolyhop.asr.AsrEvent
import vn.banqlda.trolyhop.asr.TinyAsr
import vn.banqlda.trolyhop.data.MarkKind
import vn.banqlda.trolyhop.data.Marker
import vn.banqlda.trolyhop.data.Meeting
import vn.banqlda.trolyhop.data.MeetingStore
import vn.banqlda.trolyhop.data.Segment
import java.io.File
import java.util.UUID
import kotlin.math.sqrt

/** Trạng thái phiên ghi âm, màn hình đọc trực tiếp. */
data class LiveState(
    val active: Boolean = false,
    val paused: Boolean = false,
    val meetingId: String = "",
    val title: String = "",
    val type: String = "",
    val seconds: Float = 0f,
    val levels: List<Float> = emptyList(),
    val segments: List<Segment> = emptyList(),
    val partial: String = "",
    val markers: List<Marker> = emptyList(),
    val lagSec: Float = 0f,
    val finishedId: String? = null,
    val error: String? = null,
    val taoBienBan: Boolean = false,
)

/**
 * Ghi âm chạy nền (dịch vụ tiền cảnh loại micro): màn hình tắt vẫn ghi.
 * Âm thanh vào file WAV (cập nhật phần đầu mỗi 5 giây) và vào TinyASR để hiện chữ trực tiếp.
 */
class RecordingService : Service() {
    companion object {
        private val _live = MutableStateFlow(LiveState())
        val live: StateFlow<LiveState> = _live
        private const val CHANNEL = "ghi-am"
        private const val ACTION_STOP = "stop"

        fun start(ctx: Context, title: String, type: String) {
            if (_live.value.active) return
            _live.value = LiveState(active = true, meetingId = UUID.randomUUID().toString(), title = title, type = type)
            ctx.startForegroundService(Intent(ctx, RecordingService::class.java))
        }
        fun stop(ctx: Context, taoBienBan: Boolean = false) { _live.update { it.copy(taoBienBan = taoBienBan) }; ctx.startService(Intent(ctx, RecordingService::class.java).setAction(ACTION_STOP)) }
        fun togglePause() { _live.update { it.copy(paused = !it.paused) } }
        fun mark(kind: MarkKind) { _live.update { it.copy(markers = it.markers + Marker(it.seconds, kind)) } }
        fun consumeFinished() { _live.update { it.copy(finishedId = null) } }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var thread: Thread? = null
    @Volatile private var running = false
    private var wake: PowerManager.WakeLock? = null
    private val audioQ = Channel<FloatArray>(Channel.UNLIMITED)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { finishRecording(); return START_NOT_STICKY }
        if (running) return START_STICKY
        ServiceCompat.startForeground(this, 1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "trolyhop:ghi-am").apply { acquire(6 * 60 * 60 * 1000L) }
        running = true
        startAsr()
        startCapture()
        return START_STICKY
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Ghi âm cuộc họp", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, RecordingService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle("Đang ghi âm cuộc họp")
            .setContentText(_live.value.title)
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Dừng và lưu", stop).build())
            .build()
    }

    private fun audioFile() = File(MeetingStore.dir(_live.value.meetingId), "ghi-am.wav")

    @SuppressLint("MissingPermission")
    private fun startCapture() {
        thread = Thread({
            val rate = WavWriter.RATE
            val min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val rec = try {
                AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, rate))
            } catch (t: Throwable) { _live.update { it.copy(error = "Không mở được micro: ${t.message}") }; audioQ.close(); return@Thread }
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED || rec.state != AudioRecord.STATE_INITIALIZED) {
                _live.update { it.copy(error = "Không mở được micro") }; rec.release(); audioQ.close(); return@Thread
            }
            val wav = WavWriter(audioFile())
            val buf = ShortArray(rate / 10) // 100 ms
            var lastFlush = System.currentTimeMillis()
            rec.startRecording()
            try {
                while (running) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    if (_live.value.paused) continue
                    wav.write(buf, n)
                    val f = FloatArray(n) { buf[it] / 32768f }
                    var e = 0f; for (v in f) e += v * v
                    val level = (sqrt(e / n) * 6f).coerceIn(0.02f, 1f)
                    _live.update { s -> s.copy(seconds = wav.samples / rate.toFloat(), levels = (s.levels + level).takeLast(60)) }
                    audioQ.trySend(f)
                    if (System.currentTimeMillis() - lastFlush > 5000) { wav.flushHeader(); lastFlush = System.currentTimeMillis() }
                }
            } finally {
                rec.stop(); rec.release(); wav.close()
                audioQ.close()
            }
        }, "ghi-am").apply { priority = Thread.MAX_PRIORITY; start() }
    }

    private fun startAsr() {
        scope.launch {
            val models = try { AsrEngine.ensureLoaded(this@RecordingService) } catch (t: Throwable) {
                _live.update { it.copy(error = "Chưa nạp được mô hình, vẫn ghi âm: ${t.message}") }; 0L
            }
            val dict = MeetingStore.dictionaryForAsr(this@RecordingService)
            val title = _live.value.title
            val session = if (models == 0L) 0L else withContext(AsrEngine.dispatcher) {
                TinyAsr.sessionNew(models, AsrEngine.LANG, 4).also { TinyAsr.sessionContext(it, title, dict) }
            }
            var fed = 0L
            for (chunk in audioQ) {
                if (session == 0L) continue
                // gộp phần còn đợi để theo kịp nếu máy chậm
                var batch = chunk
                while (true) { val more = audioQ.tryReceive().getOrNull() ?: break; batch += more }
                val js = withContext(AsrEngine.dispatcher) { TinyAsr.sessionPush(session, batch, batch.size) }
                fed += batch.size
                apply(AsrEngine.parseEvents(js))
                _live.update { it.copy(lagSec = (it.seconds - fed / 16000f).coerceAtLeast(0f)) }
            }
            if (session != 0L) {
                val js = withContext(AsrEngine.dispatcher) { TinyAsr.sessionFinish(session).also { TinyAsr.sessionFree(session) } }
                apply(AsrEngine.parseEvents(js))
            }
            saveAndExit()
        }
    }

    private fun apply(events: List<AsrEvent>) {
        if (events.isEmpty()) return
        _live.update { s ->
            var segs = s.segments; var partial = s.partial
            for (e in events) when (e) {
                is AsrEvent.Commit -> if (e.words.isNotEmpty()) {
                    segs = segs + Segment(e.words.first().start, e.words.last().end, vn.banqlda.trolyhop.data.LocTu.sach(e.words.joinToString(" ") { it.text }.replace(" \n", "\n").trim()))
                    partial = ""
                }
                is AsrEvent.Partial -> partial = vn.banqlda.trolyhop.data.LocTu.sach(e.text)
            }
            s.copy(segments = segs, partial = partial)
        }
    }

    private fun finishRecording() {
        running = false // luồng ghi âm đóng file và hàng đợi; luồng ASR chép nốt rồi lưu
        if (thread == null) stopSelfClean()
    }

    private fun saveAndExit() {
        val s = _live.value
        if (s.seconds < 1f) {
            MeetingStore.delete(s.meetingId)
            _live.value = LiveState(error = s.error ?: "Bản ghi quá ngắn, chưa lưu")
            stopSelfClean(); return
        }
        val segs = Meeting.applyMarkers(s.segments + (if (s.partial.isNotBlank()) listOf(Segment(s.seconds - 2, s.seconds, s.partial)) else emptyList()), s.markers)
        MeetingStore.save(Meeting(s.meetingId, s.title, s.type, System.currentTimeMillis(), s.seconds, "ghi-am.wav", segs, s.markers))
        if (s.taoBienBan) vn.banqlda.trolyhop.data.Jobs.geminiFromAudio(applicationContext, s.meetingId)
        _live.value = LiveState(finishedId = s.meetingId)
        stopSelfClean()
    }

    private fun stopSelfClean() {
        wake?.let { if (it.isHeld) it.release() }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() { running = false; scope.cancel(); super.onDestroy() }
}
