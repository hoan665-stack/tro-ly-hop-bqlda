package vn.banqlda.trolyhop.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import vn.banqlda.trolyhop.App
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Tự kiểm tra bản mới trên GitHub Releases (kho công khai), tải về và mở trình cài đặt của Android. */
object Updater {
    private const val LATEST = "https://api.github.com/repos/hoan665-stack/tro-ly-hop-bqlda/releases/latest"

    data class State(val newVersion: Int = 0, val url: String = "", val sizeMb: Int = 0, val downloading: Boolean = false, val progress: Float = 0f, val error: String? = null, val ready: File? = null)
    private val _s = MutableStateFlow(State())
    val state: StateFlow<State> = _s

    private fun current(ctx: Context): Int = ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode.toInt()

    fun check(ctx: Context) {
        val app = ctx.applicationContext
        App.scope.launch(Dispatchers.IO) {
            runCatching {
                val c = URL(LATEST).openConnection() as HttpURLConnection
                c.connectTimeout = 10_000; c.readTimeout = 15_000
                c.setRequestProperty("Accept", "application/vnd.github+json")
                if (c.responseCode != 200) return@launch
                val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                val v = j.optString("tag_name").removePrefix("ban-").toIntOrNull() ?: return@launch
                val assets = j.optJSONArray("assets") ?: return@launch
                val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.optString("name").endsWith(".apk") } ?: return@launch
                if (v > current(app)) _s.value = State(v, apk.optString("browser_download_url"), (apk.optLong("size") / 1_048_576).toInt())
            }
        }
    }

    fun download(ctx: Context) {
        val s = _s.value
        if (s.downloading || s.url.isEmpty()) return
        val app = ctx.applicationContext
        _s.value = s.copy(downloading = true, progress = 0f, error = null)
        App.scope.launch {
            try {
                val f = withContext(Dispatchers.IO) {
                    val dir = File(app.cacheDir, "update").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
                    val out = File(dir, "tro-ly-hop-${s.newVersion}.apk")
                    val c = URL(s.url).openConnection() as HttpURLConnection
                    c.instanceFollowRedirects = true; c.connectTimeout = 15_000; c.readTimeout = 60_000
                    val total = c.contentLengthLong.takeIf { it > 0 } ?: (s.sizeMb * 1_048_576L)
                    c.inputStream.use { ins -> out.outputStream().use { os ->
                        val buf = ByteArray(64 * 1024); var got = 0L
                        while (true) { val n = ins.read(buf); if (n < 0) break; os.write(buf, 0, n); got += n; if (total > 0) _s.value = _s.value.copy(progress = got / total.toFloat()) }
                    } }
                    out
                }
                _s.value = _s.value.copy(downloading = false, ready = f)
                install(app)
            } catch (t: Throwable) {
                _s.value = _s.value.copy(downloading = false, error = "Chưa tải được bản mới: ${t.message}")
            }
        }
    }

    /** Mở màn cài đặt của Android. Lần đầu Android hỏi cho phép app này cài ứng dụng. */
    fun install(ctx: Context) {
        val f = _s.value.ready ?: return
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
