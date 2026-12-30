package vn.banqlda.trolyhop

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import vn.banqlda.trolyhop.asr.AsrEngine
import vn.banqlda.trolyhop.data.MeetingStore

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        MeetingStore.init(this)
        vn.banqlda.trolyhop.ai.GeminiAi.appCtx = this
        // Nạp sẵn mô hình để bấm ghi là có chữ ngay
        scope.launch { runCatching { AsrEngine.ensureLoaded(this@App) } }
    }
    companion object { val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default) }
}
