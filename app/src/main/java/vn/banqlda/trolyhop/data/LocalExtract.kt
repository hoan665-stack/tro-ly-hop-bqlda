package vn.banqlda.trolyhop.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * Tách thông tin biên bản ngay trên máy, không gửi ra ngoài (chế độ Không gửi ra ngoài).
 * Dựa vào cách họp thường gặp: đầu buổi giới thiệu thành phần và chủ trì, cuối buổi chủ trì kết luận, giao việc.
 * Kết quả theo cùng lược đồ JSON với Gemini để dựng biên bản; chỗ không tìm thấy để "?".
 */
object LocalExtract {
    private val GIOI_THIEU = listOf("thành phần", "tham dự", "giới thiệu", "chủ trì", "đại biểu", "đại diện", "thư ký", "có mặt")
    private val GIAO_VIEC = listOf("giao", "đề nghị", "yêu cầu", "thống nhất", "hoàn thành", "chịu trách nhiệm", "khẩn trương", "trước ngày", "chậm nhất", "báo cáo", "tham mưu", "phối hợp")
    private val DONG_TU = "chủ trì|thực hiện|khẩn trương|hoàn thành|tham mưu|rà soát|báo cáo|phối hợp|lập|kiểm tra|có trách nhiệm|chuẩn bị|tổng hợp|làm việc|gửi|trình"

    fun extract(m: Meeting): JSONObject {
        val segs = m.segments
        val dur = m.durationSec.coerceAtLeast(segs.lastOrNull()?.end ?: 0f)
        val out = JSONObject()

        // Phần giới thiệu: 5 phút đầu hoặc 15% đầu buổi
        val dauBuoi = maxOf(300f, dur * 0.15f)
        val gioiThieu = segs.filter { it.start <= dauBuoi && GIOI_THIEU.any { k -> it.text.contains(k, true) } }
        out.put("thanh_phan", JSONArray().apply { gioiThieu.forEach { put(JSONObject().put("don_vi", it.text.trim().trimEnd('.')).put("nguoi", JSONArray())) } })
        chuTri(gioiThieu.joinToString(" ") { it.text })?.let { out.put("chu_tri", JSONObject().put("ten", it).put("chuc_vu", "")) }

        // Phần kết luận: từ câu "kết luận" cuối cùng ở nửa sau buổi họp, nếu không có thì 25% cuối
        val iKl = segs.indexOfLast { it.start >= dur * 0.5f && it.text.contains("kết luận", true) }
        val cuoi = if (iKl >= 0) segs.drop(iKl) else segs.filter { it.start >= dur * 0.75f }
        val chon = LinkedHashMap<String, Segment>()
        cuoi.filter { s -> GIAO_VIEC.any { s.text.contains(it, true) } }.forEach { chon[it.text.trim()] = it }
        segs.filter { it.mark == MarkKind.KET_LUAN || it.mark == MarkKind.GIAO_VIEC }.forEach { chon[it.text.trim()] = it }
        val nam = Calendar.getInstance().apply { timeInMillis = m.createdAt }
        out.put("ket_luan", JSONArray().apply {
            chon.values.sortedBy { it.start }.forEach { s ->
                val t = s.text.trim().trimEnd('.')
                put(JSONObject().put("noi_dung", t).put("thuc_hien", thucHien(t) ?: "?").put("phoi_hop", phoiHop(t) ?: "")
                    .put("han", han(t, nam) ?: "?").put("ho_so", ""))
            }
        })
        out.put("thao_luan", JSONArray().apply {
            segs.filter { it.mark == MarkKind.GHI_CHU }.forEach { put(JSONObject().put("van_de", it.text.trim()).put("y_kien", JSONArray())) }
        })
        if (gioiThieu.isEmpty() || chon.isEmpty()) out.put("canh_bao", JSONArray().apply {
            if (gioiThieu.isEmpty()) put("Không tìm thấy phần giới thiệu thành phần ở đầu buổi họp, thư ký điền tay.")
            if (chon.isEmpty()) put("Không tìm thấy phần kết luận của chủ trì, thư ký điền tay hoặc đánh dấu Kết luận khi họp.")
        })
        return out
    }

    private val CHUC_DANH = setOf("phó", "chủ", "giám", "trưởng", "bí", "thứ", "tổng", "chánh", "kế", "ủy", "uỷ", "đại", "thường", "vụ", "cục", "sở", "phòng", "ban", "người")
    /** Viết hoa họ tên, bỏ phần chức danh phía sau ("nguyễn văn an phó chủ tịch" thành "Nguyễn Văn An"). */
    private fun hoa(s: String) = s.trim().split(Regex("\\s+")).takeWhile { it.lowercase() !in CHUC_DANH }.joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }

    private fun chuTri(t: String): String? {
        Regex("(?i)(?:đồng chí|ông|bà)\\s+((?:\\p{L}+\\s+){1,3}\\p{L}+)[^.]{0,60}?chủ trì").find(t)?.let { hoa(it.groupValues[1]).takeIf { n -> n.contains(' ') }?.let { n -> return n } }
        Regex("(?i)chủ trì(?: cuộc họp| hội nghị)?\\s*(?:là|:)?\\s*(?:đồng chí|ông|bà)\\s+((?:\\p{L}+\\s+){1,3}\\p{L}+)").find(t)?.let { hoa(it.groupValues[1]).takeIf { n -> n.contains(' ') }?.let { n -> return n } }
        return null
    }

    private fun thucHien(t: String): String? =
        Regex("(?i)(?:giao(?: cho)?|đề nghị|yêu cầu)\\s+([^,.;:]{2,60}?)(?=\\s+(?:$DONG_TU)(?=\\s|$|[,.;:])|[,.;:]|$)").find(t)?.groupValues?.get(1)
            ?.trim()?.split(Regex("\\s+"))?.take(8)?.joinToString(" ")?.takeIf { it.length >= 2 }?.replaceFirstChar { it.uppercase() }

    private fun phoiHop(t: String): String? =
        Regex("(?i)phối hợp(?: với)?\\s+([^,.;:]{2,60}?)(?=\\s+(?:$DONG_TU|trước|chậm nhất|trong)(?=\\s|$|[,.;:])|[,.;:]|$)").find(t)?.groupValues?.get(1)?.trim()?.split(Regex("\\s+"))?.take(8)?.joinToString(" ")

    /** Thời hạn "trước ngày 15/1", "chậm nhất ngày 15 tháng 1 năm 2027" thành YYYY-MM-DD. */
    private fun han(t: String, hop: Calendar): String? {
        val r = Regex("(?i)(?:trước|chậm nhất|hạn|trong)\\s*(?:ngày)?\\s*(\\d{1,2})\\s*(?:/|-|tháng)\\s*(\\d{1,2})(?:\\s*(?:/|-|năm)\\s*(\\d{4}))?").find(t) ?: return null
        val d = r.groupValues[1].toInt(); val mo = r.groupValues[2].toInt()
        if (d !in 1..31 || mo !in 1..12) return null
        var y = r.groupValues[3].toIntOrNull() ?: hop.get(Calendar.YEAR)
        if (r.groupValues[3].isEmpty() && mo < hop.get(Calendar.MONTH) + 1) y += 1
        return "%04d-%02d-%02d".format(y, mo, d)
    }
}
