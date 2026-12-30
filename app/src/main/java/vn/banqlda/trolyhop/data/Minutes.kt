package vn.banqlda.trolyhop.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Loại đoạn trong biên bản: đề mục in đậm, mục nhỏ, đoạn văn, gạch đầu dòng. */
/** BANG: chỗ đặt bảng phân công công việc (dựng từ danh sách kết luận). */
enum class BlockKind { DE_MUC, MUC_NHO, DOAN, GACH, BANG }
data class Block(val kind: BlockKind, val text: String)

/** Một kết luận đủ 4 yếu tố (để theo dõi ở bước sau). */
data class Conclusion(val noiDung: String, val thucHien: String, val phoiHop: String, val han: String, val hoSo: String)
data class SpeakerSummary(val nguoi: String, val tomTat: String)

/**
 * Biên bản họp theo Mẫu 1.9 Phụ lục III NĐ 30/2020/NĐ-CP.
 * Chỗ còn thiếu ghi "[cần bổ sung]" và hiện màu đỏ để thư ký điền.
 */
data class Minutes(
    val coQuanChuQuan: String,
    val tenBan: String,
    val so: String,
    val tenCuocHop: String,
    val blocks: List<Block>,
    val thuKy: String,
    val chuToa: String,
    val chuToaChucVu: String,
    val noiNhan: List<String>,
    val tomTat: String,
    val ketLuan: List<Conclusion>,
    val canhBao: List<String>,
    val chinhThuc: Boolean = false,
    val taoLuc: Long = System.currentTimeMillis(),
    val tomTatNguoi: List<SpeakerSummary> = emptyList(),
) {
    /** Đổi một tên (hoặc nhãn "Người nói N") thành tên khác trong toàn bộ biên bản. */
    fun rename(old: String, new: String): Minutes {
        if (old.isBlank() || new.isBlank() || old == new) return this
        val re = Regex(Regex.escape(old) + "(?![0-9])")
        fun r(t: String) = re.replace(t, Regex.escapeReplacement(new))
        return copy(
            tenCuocHop = r(tenCuocHop), blocks = blocks.map { it.copy(text = r(it.text)) }, thuKy = r(thuKy), chuToa = r(chuToa),
            tomTat = r(tomTat), canhBao = canhBao.map(::r),
            ketLuan = ketLuan.map { it.copy(noiDung = r(it.noiDung), thucHien = r(it.thucHien), phoiHop = r(it.phoiHop)) },
            tomTatNguoi = tomTatNguoi.map { SpeakerSummary(r(it.nguoi), r(it.tomTat)) },
        )
    }

    /** Văn bản thuần để copy dán vào Zalo, email. */
    fun plainText(): String = buildString {
        if (coQuanChuQuan.isNotBlank()) appendLine(coQuanChuQuan.uppercase())
        appendLine(tenBan.uppercase()); appendLine("Số: $so"); appendLine()
        appendLine("BIÊN BẢN"); appendLine(tenCuocHop); appendLine()
        blocks.forEach { b ->
            if (b.kind == BlockKind.BANG) {
                appendLine(b.text)
                ketLuan.forEachIndexed { i, k -> appendLine("${i + 1}. ${k.noiDung} | Thực hiện: ${k.thucHien.ifBlank { "?" }}" + (if (k.phoiHop.isNotBlank()) " | Phối hợp: ${k.phoiHop}" else "") + " | Hạn: ${k.han.ifBlank { "?" }}") }
            } else appendLine(b.text)
        }
        appendLine(); appendLine("THƯ KÝ: $thuKy"); appendLine("CHỦ TỌA: $chuToa")
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("coQuanChuQuan", coQuanChuQuan); put("tenBan", tenBan); put("so", so); put("tenCuocHop", tenCuocHop)
        put("blocks", JSONArray().apply { blocks.forEach { put(JSONObject().put("k", it.kind.name).put("t", it.text)) } })
        put("thuKy", thuKy); put("chuToa", chuToa); put("chuToaChucVu", chuToaChucVu)
        put("noiNhan", JSONArray(noiNhan)); put("tomTat", tomTat); put("canhBao", JSONArray(canhBao))
        put("ketLuan", JSONArray().apply { ketLuan.forEach { put(JSONObject().put("noi_dung", it.noiDung).put("thuc_hien", it.thucHien).put("phoi_hop", it.phoiHop).put("han", it.han).put("ho_so", it.hoSo)) } })
        put("chinhThuc", chinhThuc); put("taoLuc", taoLuc)
        put("tomTatNguoi", JSONArray().apply { tomTatNguoi.forEach { put(JSONObject().put("nguoi", it.nguoi).put("tom_tat", it.tomTat)) } })
    }

    companion object {
        const val THIEU = "[cần bổ sung]"

        fun file(id: String) = File(MeetingStore.dir(id), "bien-ban.json")
        fun load(id: String): Minutes? = runCatching { fromJson(JSONObject(file(id).readText())) }.getOrNull()
        fun save(id: String, m: Minutes) { val f = file(id); val t = File(f.path + ".tmp"); t.writeText(m.toJson().toString()); t.renameTo(f) }

        fun fromJson(o: JSONObject) = Minutes(
            o.optString("coQuanChuQuan"), o.optString("tenBan"), o.optString("so"), o.optString("tenCuocHop"),
            o.optJSONArray("blocks")?.let { a -> (0 until a.length()).map { val b = a.getJSONObject(it); Block(runCatching { BlockKind.valueOf(b.optString("k")) }.getOrDefault(BlockKind.DOAN), b.optString("t")) } } ?: emptyList(),
            o.optString("thuKy"), o.optString("chuToa"), o.optString("chuToaChucVu"),
            strings(o.optJSONArray("noiNhan")), o.optString("tomTat"),
            conclusions(o.optJSONArray("ketLuan")), strings(o.optJSONArray("canhBao")),
            o.optBoolean("chinhThuc"), o.optLong("taoLuc"), speakers(o.optJSONArray("tomTatNguoi")),
        )

        fun speakers(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.getJSONObject(it) }
            .filter { it.optString("tom_tat").isNotBlank() }.map { SpeakerSummary(it.optString("nguoi"), it.optString("tom_tat")) }

        fun strings(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }
        fun conclusions(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map {
            val k = a.getJSONObject(it); Conclusion(k.optString("noi_dung"), k.optString("thuc_hien"), k.optString("phoi_hop"), k.optString("han"), k.optString("ho_so"))
        }

        private fun v(s: String?) = s?.trim()?.takeIf { it.isNotEmpty() && it != "?" } ?: THIEU
        private val DANH_XUNG = Regex("^(ông|bà|đồng chí|đ/c|anh|chị)\\s+", RegexOption.IGNORE_CASE)
        private fun tenKhoa(t: String?) = (t ?: "").trim().replace(DANH_XUNG, "").lowercase().takeIf { it != "?" } ?: ""
        /** "Ông Nguyễn Văn A". Không rõ ông hay bà thì ghi "Ông/Bà" để thư ký sửa. */
        private fun nguoi(ten: String?, dx: String?): String {
            var t = v(ten); var tien = "Ông/Bà"
            val m = DANH_XUNG.find(t)
            if (m != null) {
                val w = m.groupValues[1].lowercase()
                tien = if (w == "ông" || w == "anh") "Ông" else if (w == "bà" || w == "chị") "Bà" else "Đồng chí"
                t = t.substring(m.range.last + 1).trim()
            } else {
                val d = (dx ?: "").trim().lowercase()
                if (d == "ông") tien = "Ông" else if (d == "bà") tien = "Bà" else if (d == "đồng chí") tien = "Đồng chí"
            }
            return "$tien $t"
        }
        private fun daiDien(u: String?): String {
            val x = (u ?: "").trim().trimEnd('.', ':', ';').replace(Regex("^đại diện\\s+", RegexOption.IGNORE_CASE), "")
            return "Đại diện " + v(x)
        }
        /** Dòng Cài đặt "Đơn vị: Tên, chức vụ; Tên, chức vụ". */
        private fun thuongLe(x: String): JSONObject {
            val i = x.indexOf(':'); val ng = JSONArray()
            if (i >= 0) x.substring(i + 1).split(';').map { it.trim().trimEnd('.') }.filter { it.isNotEmpty() }.forEach { p ->
                val j = p.indexOf(','); ng.put(JSONObject().put("ten", if (j >= 0) p.substring(0, j).trim() else p).put("chuc_vu", if (j >= 0) p.substring(j + 1).trim() else ""))
            }
            return JSONObject().put("don_vi", if (i >= 0) x.substring(0, i).trim() else x.trim()).put("nguoi", ng)
        }
        private fun ngay(iso: String): String = runCatching {
            SimpleDateFormat("dd/MM/yyyy", Locale("vi")).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(iso)!!)
        }.getOrDefault(v(iso))

        /** Dựng biên bản từ kết quả Claude (JSON theo lược đồ của MinutesAi) và thông tin cuộc họp. */
        fun build(meeting: Meeting, ai: JSONObject, s: AppSettings): Minutes {
            val ketThuc = Date(meeting.createdAt)
            val batDau = Date(meeting.createdAt - (meeting.durationSec * 1000).toLong())
            val gio = SimpleDateFormat("HH 'giờ' mm", Locale("vi"))
            val ngayDai = SimpleDateFormat("dd 'tháng' MM 'năm' yyyy", Locale("vi"))
            val b = ArrayList<Block>()
            fun add(k: BlockKind, t: String) { if (t.isNotBlank()) b += Block(k, t) }

            val chuTri = ai.optJSONObject("chu_tri")
            val thuKy = ai.optJSONObject("thu_ky")
            val chuTriTen = chuTri?.optString("ten")?.takeIf { it.isNotBlank() && it != "?" } ?: s.chuTri
            val chuTriCv = chuTri?.optString("chuc_vu")?.takeIf { it.isNotBlank() && it != "?" } ?: s.chuTriChucVu
            val thuKyTen = thuKy?.optString("ten")?.takeIf { it.isNotBlank() && it != "?" } ?: s.thuKy
            val thuKyCv = thuKy?.optString("chuc_vu")?.takeIf { it.isNotBlank() && it != "?" } ?: s.thuKyChucVu

            val tenHop = ai.optString("ten_cuoc_hop").ifBlank { meeting.title }
            add(BlockKind.DOAN, "Thời gian bắt đầu: ${gio.format(batDau)}, ngày ${ngayDai.format(batDau)}.")
            add(BlockKind.DOAN, "Địa điểm: ${v(ai.optString("dia_diem").ifBlank { s.diaDiem }).trimEnd('.')}.")
            var soLa = 0
            fun la() = listOf("I", "II", "III", "IV", "V", "VI")[soLa++]
            add(BlockKind.DE_MUC, "${la()}. THÀNH PHẦN THAM DỰ")
            val tp = JSONArray(); ai.optJSONArray("thanh_phan")?.let { a -> for (i in 0 until a.length()) tp.put(a.get(i)) }
            // Thành phần thường lệ trong Cài đặt: thêm những người, đơn vị chưa được giới thiệu trong cuộc họp
            val daCo = (0 until tp.length()).joinToString(" | ") { i -> val d = tp.getJSONObject(i); (listOf(d.optString("don_vi")) + (d.optJSONArray("nguoi")?.let { a -> (0 until a.length()).map { a.getJSONObject(it).optString("ten") } } ?: emptyList())).joinToString(" ") }.lowercase()
            s.thanhPhanList().forEach { x -> val k = x.split(':', ',').first().trim().lowercase(); if (k.isNotEmpty() && !daCo.contains(k)) tp.put(thuongLe(x)) }
            add(BlockKind.DOAN, "1. Chủ trì (chủ tọa): ${nguoi(chuTriTen, chuTri?.optString("danh_xung"))}, ${v(chuTriCv).trimEnd('.')}.")
            add(BlockKind.DOAN, "2. Thư ký (người ghi biên bản): ${nguoi(thuKyTen, thuKy?.optString("danh_xung"))}, ${v(thuKyCv).trimEnd('.')}.")
            val tong = ai.optString("tong_so_nguoi").filter { it.isDigit() }.toIntOrNull()?.takeIf { it > 0 }
            add(BlockKind.DOAN, "3. Đại biểu tham dự" + (tong?.let { " (tổng số $it người)" } ?: "") + ":")
            val boQua = listOf(tenKhoa(chuTriTen), tenKhoa(thuKyTen)).filter { it.isNotEmpty() }
            var coAi = false
            for (i in 0 until tp.length()) {
                val d = tp.getJSONObject(i)
                val ds = d.optJSONArray("nguoi")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList()
                val con = ds.filter { tenKhoa(it.optString("ten")) !in boQua }
                if (ds.isNotEmpty() && con.isEmpty()) continue
                coAi = true
                val dv = daiDien(d.optString("don_vi"))
                fun dong(n: JSONObject?) = nguoi(n?.optString("ten"), n?.optString("danh_xung")) + ", " + v(n?.optString("chuc_vu")).trimEnd('.') + "."
                if (con.size <= 1) add(BlockKind.GACH, "- $dv: " + dong(con.firstOrNull()))
                else { add(BlockKind.GACH, "- $dv:"); con.forEach { add(BlockKind.GACH, "+ " + dong(it)) } }
            }
            if (!coAi) add(BlockKind.GACH, "- $THIEU")
            ai.optJSONArray("vang_mat")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optString("ten").isNotBlank() && it.optString("ten") != "?" } }?.takeIf { it.isNotEmpty() }?.let { vm ->
                add(BlockKind.DOAN, "4. Vắng mặt: " + vm.joinToString("; ") { n -> nguoi(n.optString("ten"), n.optString("danh_xung")) + (n.optString("ly_do").takeIf { it.isNotBlank() && it != "?" }?.let { " ($it)" } ?: "") } + ".")
            }

            add(BlockKind.DE_MUC, "${la()}. NỘI DUNG CUỘC HỌP")
            var muc = 1
            ai.optJSONArray("bao_cao")?.takeIf { it.length() > 0 }?.let { a ->
                add(BlockKind.MUC_NHO, "${muc++}. Báo cáo của các đơn vị")
                for (i in 0 until a.length()) { val r = a.getJSONObject(i); add(BlockKind.GACH, "- ${v(r.optString("don_vi"))}: " + strings(r.optJSONArray("noi_dung")).joinToString(" ")) }
            }
            ai.optJSONArray("thao_luan")?.takeIf { it.length() > 0 }?.let { a ->
                add(BlockKind.MUC_NHO, "${muc++}. Ý kiến thảo luận")
                for (i in 0 until a.length()) {
                    val t = a.getJSONObject(i)
                    add(BlockKind.DOAN, "${'a' + i}) ${t.optString("van_de")}")
                    t.optJSONArray("y_kien")?.let { y -> for (j in 0 until y.length()) { val k = y.getJSONObject(j); add(BlockKind.GACH, "- ${v(k.optString("nguoi"))}: ${k.optString("y_kien")}") } }
                }
            }
            if (muc == 1) add(BlockKind.DOAN, THIEU)

            ai.optJSONObject("bieu_quyet")?.let { q ->
                val tongPhieu = q.optString("tong_so").filter { it.isDigit() }.toIntOrNull() ?: return@let
                if (tongPhieu <= 0) return@let
                fun so(x: String) = x.filter { it.isDigit() }.toIntOrNull()
                fun pt(n: Int?) = if (n == null) "$THIEU phiếu" else "$n phiếu, chiếm ${"%.1f".format(Locale("vi"), n * 100.0 / tongPhieu).removeSuffix(",0")}%"
                add(BlockKind.DE_MUC, "${la()}. KẾT QUẢ BIỂU QUYẾT, THÔNG QUA")
                q.optString("noi_dung").takeIf { it.isNotBlank() && it != "?" }?.let { add(BlockKind.DOAN, "Nội dung biểu quyết: ${it.trimEnd('.')}.") }
                add(BlockKind.GACH, "- Tổng số phiếu: $tongPhieu phiếu.")
                add(BlockKind.GACH, "- Số phiếu tán thành: ${pt(so(q.optString("tan_thanh")))}.")
                add(BlockKind.GACH, "- Số phiếu không tán thành: ${pt(so(q.optString("khong_tan_thanh")))}.")
            }

            val kl = conclusions(ai.optJSONArray("ket_luan"))
            add(BlockKind.DE_MUC, "${la()}. KẾT LUẬN CỦA CHỦ TRÌ")
            if (kl.isEmpty()) add(BlockKind.DOAN, THIEU)
            kl.forEachIndexed { i, k ->
                val phoiHop = k.phoiHop.takeIf { it.isNotBlank() && it != "?" }?.let { "; phối hợp: $it" } ?: ""
                val hoSo = k.hoSo.takeIf { it.isNotBlank() && it != "?" }?.let { " Hồ sơ: $it." } ?: ""
                add(BlockKind.DOAN, "${i + 1}. ${k.noiDung.trimEnd('.')}. Đơn vị thực hiện: ${v(k.thucHien)}$phoiHop. Thời hạn: ${ngay(k.han)}.$hoSo")
            }
            if (kl.isNotEmpty()) b += Block(BlockKind.BANG, "Bảng phân công công việc:")
            ai.optJSONArray("chua_thong_nhat")?.takeIf { it.length() > 0 }?.let { a ->
                add(BlockKind.MUC_NHO, "Các vấn đề chưa thống nhất:")
                for (i in 0 until a.length()) { val r = a.getJSONObject(i); add(BlockKind.GACH, "- ${r.optString("van_de")}: ${r.optString("huong_xu_ly")}") }
            }
            ai.optString("hop_tiep_theo").takeIf { it.isNotBlank() && it != "?" }?.let { add(BlockKind.DOAN, "Cuộc họp tiếp theo: $it.") }
            add(BlockKind.DOAN, "Cuộc họp kết thúc vào ${gio.format(ketThuc)}, ngày ${ngayDai.format(ketThuc)}./.")

            return Minutes(
                coQuanChuQuan = s.coQuanChuQuan, tenBan = s.tenBan, so = "     /${s.kyHieu}",
                tenCuocHop = tenHop,
                blocks = b, thuKy = thuKyTen, chuToa = chuTriTen, chuToaChucVu = chuTriCv,
                noiNhan = s.noiNhan.lines().map { it.trim() }.filter { it.isNotEmpty() },
                tomTat = ai.optString("tom_tat"), ketLuan = kl, canhBao = strings(ai.optJSONArray("canh_bao")),
                tomTatNguoi = speakers(ai.optJSONArray("tom_tat_nguoi")),
            )
        }
    }
}
