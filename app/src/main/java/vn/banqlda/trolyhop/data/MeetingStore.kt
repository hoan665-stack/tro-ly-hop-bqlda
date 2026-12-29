package vn.banqlda.trolyhop.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.io.File

/** Lưu mỗi cuộc họp vào thư mục riêng: meeting.json + file ghi âm. */
object MeetingStore {
    private lateinit var root: File
    private val _all = MutableStateFlow<List<Meeting>>(emptyList())
    val all: StateFlow<List<Meeting>> = _all

    fun init(ctx: Context) {
        root = File(ctx.filesDir, "meetings").apply { mkdirs() }
        reload()
    }

    fun dir(id: String) = File(root, id).apply { mkdirs() }

    fun reload() {
        _all.value = root.listFiles()?.mapNotNull { d ->
            runCatching { Meeting.fromJson(JSONObject(File(d, "meeting.json").readText())) }.getOrNull()
        }?.sortedByDescending { it.createdAt } ?: emptyList()
    }

    fun get(id: String): Meeting? = _all.value.firstOrNull { it.id == id }

    @Synchronized
    fun save(m: Meeting) {
        val d = dir(m.id)
        val tmp = File(d, "meeting.json.tmp")
        tmp.writeText(m.toJson().toString())
        tmp.renameTo(File(d, "meeting.json"))
        reload()
    }

    fun audio(m: Meeting) = File(dir(m.id), m.audioFile)

    fun delete(id: String) { dir(id).deleteRecursively(); reload() }

    /** Các file âm thanh của cuộc họp (bản gốc và bản nén). */
    fun audioFiles(m: Meeting): List<File> = dir(m.id).listFiles()?.filter { it.name.startsWith("ghi-am") && it.isFile } ?: emptyList()

    /** Chỉ xóa file ghi âm, giữ lời thoại và biên bản. */
    fun deleteAudio(m: Meeting) { audioFiles(m).forEach { it.delete() }; reload() }

    // Từ điển chuyên ngành: một cụm từ mỗi dòng, đưa vào TinyASR để nhận đúng hơn
    fun dictionary(ctx: Context): String = File(ctx.filesDir, "tu-dien.txt").takeIf { it.exists() }?.readText() ?: MAC_DINH
    fun saveDictionary(ctx: Context, text: String) = File(ctx.filesDir, "tu-dien.txt").writeText(text)
    fun dictionaryForAsr(ctx: Context): String = dictionary(ctx).lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")

    private const val MAC_DINH = "Ban quản lý dự án\nGPMB\ngiải phóng mặt bằng\ntư vấn giám sát\nnhà thầu thi công\nkhớp sắt\ncốt thép\nđổ bê tông\nnghiệm thu\ncống hộp\nsan nền\nkhối lượng\nbiện pháp thi công\nhồ sơ hoàn công\ngiải ngân"
}
