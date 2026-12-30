package vn.banqlda.trolyhop.data

import org.json.JSONArray
import org.json.JSONObject

enum class MarkKind(val label: String) { KET_LUAN("Kết luận"), GIAO_VIEC("Giao việc"), GHI_CHU("Ghi chú") }

data class Segment(val start: Float, val end: Float, val text: String, val mark: MarkKind? = null, val speaker: String = "")
data class Marker(val at: Float, val kind: MarkKind)

data class Meeting(
    val id: String,
    val title: String,
    val type: String,
    val createdAt: Long,
    val durationSec: Float,
    val audioFile: String,
    val segments: List<Segment>,
    val markers: List<Marker>,
    val note: String = "",
    /** Nhãn người nói ("Người nói 1") đổi sang tên thật. */
    val speakers: Map<String, String> = emptyMap(),
    /** true khi lời thoại do Gemini nghe lại file và tách người nói. */
    val diarized: Boolean = false,
) {
    fun speakerName(label: String) = speakers[label]?.takeIf { it.isNotBlank() } ?: label
    fun speakerLabels(): List<String> = segments.map { it.speaker }.filter { it.isNotBlank() }.distinct()

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("title", title); put("type", type); put("createdAt", createdAt)
        put("durationSec", durationSec.toDouble()); put("audioFile", audioFile); put("note", note); put("diarized", diarized)
        put("speakers", JSONObject().apply { speakers.forEach { (k, v) -> put(k, v) } })
        put("segments", JSONArray().apply { segments.forEach { s -> put(JSONObject().apply { put("start", s.start.toDouble()); put("end", s.end.toDouble()); put("text", s.text); s.mark?.let { put("mark", it.name) }; if (s.speaker.isNotEmpty()) put("speaker", s.speaker) }) } })
        put("markers", JSONArray().apply { markers.forEach { m -> put(JSONObject().apply { put("at", m.at.toDouble()); put("kind", m.kind.name) }) } })
    }

    fun plainText(): String = buildString {
        appendLine(title); appendLine()
        segments.forEach { s -> append("[").append(fmt(s.start)).append("] "); if (s.speaker.isNotEmpty()) append(speakerName(s.speaker)).append(": "); s.mark?.let { append("(").append(it.label).append(") ") }; appendLine(s.text) }
    }

    companion object {
        fun fromJson(o: JSONObject) = Meeting(
            id = o.getString("id"), title = o.optString("title"), type = o.optString("type"),
            createdAt = o.optLong("createdAt"), durationSec = o.optDouble("durationSec").toFloat(),
            audioFile = o.optString("audioFile"), note = o.optString("note"),
            segments = o.optJSONArray("segments")?.let { a -> (0 until a.length()).map { val s = a.getJSONObject(it); Segment(s.optDouble("start").toFloat(), s.optDouble("end").toFloat(), LocTu.sach(s.optString("text")), s.optString("mark").takeIf { m -> m.isNotEmpty() }?.let { m -> runCatching { MarkKind.valueOf(m) }.getOrNull() }, s.optString("speaker")) } } ?: emptyList(),
            speakers = o.optJSONObject("speakers")?.let { j -> j.keys().asSequence().associateWith { j.optString(it) } } ?: emptyMap(),
            diarized = o.optBoolean("diarized"),
            markers = o.optJSONArray("markers")?.let { a -> (0 until a.length()).mapNotNull { val m = a.getJSONObject(it); runCatching { Marker(m.optDouble("at").toFloat(), MarkKind.valueOf(m.optString("kind"))) }.getOrNull() } } ?: emptyList(),
        )

        fun fmt(sec: Float): String {
            val t = sec.toInt().coerceAtLeast(0)
            val h = t / 3600; val m = (t % 3600) / 60; val s = t % 60
            return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
        }

        /** Gán dấu (Kết luận, Giao việc...) vào câu đang nói lúc bấm, hoặc câu gần nhất sau đó. */
        fun applyMarkers(segs: List<Segment>, marks: List<Marker>): List<Segment> {
            if (marks.isEmpty()) return segs
            val out = segs.toMutableList()
            for (m in marks) {
                var idx = out.indexOfFirst { m.at >= it.start - 0.5f && m.at <= it.end + 1.5f }
                if (idx < 0) idx = out.indexOfFirst { it.start >= m.at }
                if (idx < 0) idx = out.lastIndex
                if (idx >= 0) out[idx] = out[idx].copy(mark = m.kind)
            }
            return out
        }
    }
}
