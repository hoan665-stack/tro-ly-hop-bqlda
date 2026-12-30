package vn.banqlda.trolyhop.export

import vn.banqlda.trolyhop.data.BlockKind
import vn.banqlda.trolyhop.data.Minutes
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Ghi biên bản ra Word (.docx) theo thể thức NĐ 30/2020 (Phụ lục I, Mẫu 1.9 Phụ lục III):
 * A4, lề trên 20, dưới 20, trái 30, phải 15 mm; Times New Roman; nội dung cỡ 13, đều hai lề, thụt đầu dòng 1 cm.
 * Chỗ "[cần bổ sung]" tô đỏ để thư ký điền.
 */
object DocxWriter {
    private const val RED = "C00000"

    fun write(m: Minutes, out: File) {
        ZipOutputStream(out.outputStream()).use { z ->
            fun put(name: String, s: String) { z.putNextEntry(ZipEntry(name)); z.write(s.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            put("[Content_Types].xml", CONTENT_TYPES)
            put("_rels/.rels", RELS)
            put("word/_rels/document.xml.rels", DOC_RELS)
            put("word/styles.xml", STYLES)
            put("word/settings.xml", SETTINGS)
            put("word/document.xml", document(m))
        }
    }

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun run(t: String, sz: Int = 26, b: Boolean = false, i: Boolean = false, u: Boolean = false, color: String? = null): String {
        val pr = buildString {
            if (b) append("<w:b/><w:bCs/>"); if (i) append("<w:i/><w:iCs/>"); if (u) append("<w:u w:val=\"single\"/>")
            if (color != null) append("<w:color w:val=\"$color\"/>")
            append("<w:sz w:val=\"$sz\"/><w:szCs w:val=\"$sz\"/>")
        }
        return "<w:r><w:rPr>$pr</w:rPr><w:t xml:space=\"preserve\">${esc(t)}</w:t></w:r>"
    }

    /** Tách chỗ còn thiếu để tô đỏ. */
    private fun runs(t: String, sz: Int = 26, b: Boolean = false, i: Boolean = false): String {
        val parts = t.split(Minutes.THIEU)
        return parts.mapIndexed { k, p -> run(p, sz, b, i) + if (k < parts.lastIndex) run(Minutes.THIEU, sz, b, i, color = RED) else "" }.joinToString("")
    }

    private fun p(content: String, align: String = "both", indent: Int = 0, after: Int = 120, before: Int = 0, keep: Boolean = false) =
        "<w:p><w:pPr>${if (keep) "<w:keepNext/>" else ""}<w:spacing w:before=\"$before\" w:after=\"$after\" w:line=\"288\" w:lineRule=\"auto\"/>" +
            (if (indent != 0) "<w:ind w:firstLine=\"$indent\"/>" else "") + "<w:jc w:val=\"$align\"/></w:pPr>$content</w:p>"

    private fun cell(width: Int, inner: String) =
        "<w:tc><w:tcPr><w:tcW w:w=\"$width\" w:type=\"dxa\"/></w:tcPr>$inner</w:tc>"

    private fun table(widths: List<Int>, cells: List<String>) = buildString {
        append("<w:tbl><w:tblPr><w:tblW w:w=\"${widths.sum()}\" w:type=\"dxa\"/><w:jc w:val=\"center\"/><w:tblBorders>")
        listOf("top", "left", "bottom", "right", "insideH", "insideV").forEach { append("<w:$it w:val=\"nil\"/>") }
        append("</w:tblBorders><w:tblLayout w:type=\"fixed\"/><w:tblCellMar><w:left w:w=\"0\" w:type=\"dxa\"/><w:right w:w=\"0\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr><w:tblGrid>")
        widths.forEach { append("<w:gridCol w:w=\"$it\"/>") }
        append("</w:tblGrid><w:tr>")
        widths.forEachIndexed { k, w -> append(cell(w, cells[k])) }
        append("</w:tr></w:tbl>")
    }

    /** Bảng phân công công việc có viền: TT, nội dung, thực hiện, phối hợp, thời hạn. */
    private fun taskTable(m: Minutes): String = buildString {
        val w = listOf(567, 3988, 1800, 1700, 1300)
        fun c(width: Int, t: String, b: Boolean = false, align: String = "left", req: Boolean = true) =
            "<w:tc><w:tcPr><w:tcW w:w=\"$width\" w:type=\"dxa\"/></w:tcPr>" + p(if (req && (t == Minutes.THIEU || t == "?" || t.isBlank())) run(Minutes.THIEU, 24, color = RED) else run(t, 24, b = b), align, after = 40, before = 40) + "</w:tc>"
        append("<w:tbl><w:tblPr><w:tblW w:w=\"${w.sum()}\" w:type=\"dxa\"/><w:tblBorders>")
        listOf("top", "left", "bottom", "right", "insideH", "insideV").forEach { append("<w:$it w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"000000\"/>") }
        append("</w:tblBorders><w:tblLayout w:type=\"fixed\"/><w:tblCellMar><w:left w:w=\"80\" w:type=\"dxa\"/><w:right w:w=\"80\" w:type=\"dxa\"/></w:tblCellMar></w:tblPr><w:tblGrid>")
        w.forEach { append("<w:gridCol w:w=\"$it\"/>") }
        append("</w:tblGrid><w:tr><w:trPr><w:tblHeader/></w:trPr>")
        listOf("TT", "Nội dung công việc", "Đơn vị thực hiện", "Phối hợp", "Thời hạn").forEachIndexed { i, h -> append(c(w[i], h, b = true, align = "center")) }
        append("</w:tr>")
        m.ketLuan.forEachIndexed { i, k ->
            val han = runCatching { java.text.SimpleDateFormat("dd/MM/yyyy").format(java.text.SimpleDateFormat("yyyy-MM-dd").parse(k.han)!!) }.getOrDefault(k.han)
            append("<w:tr>"); append(c(w[0], "${i + 1}", align = "center")); append(c(w[1], k.noiDung)); append(c(w[2], k.thucHien))
            append(c(w[3], k.phoiHop.takeIf { it != "?" } ?: "", req = false)); append(c(w[4], han, align = "center")); append("</w:tr>")
        }
        append("</w:tbl>")
        append(p("", after = 60))
    }

    private fun document(m: Minutes): String {
        // vùng chữ: 210 - 30 - 15 = 165 mm = 9355 twip
        val left = buildString {
            if (m.coQuanChuQuan.isNotBlank()) append(p(run(m.coQuanChuQuan.uppercase(), 24), "center", after = 0))
            append(p(run(m.tenBan.uppercase(), 24, b = true), "center", after = 0))
            append(p(run("──────", 24), "center", after = 60))
            append(p(run("Số: ${m.so}", 26), "center", after = 0))
        }
        val right = buildString {
            append(p(run("CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM", 24, b = true), "center", after = 0))
            append(p(run("Độc lập - Tự do - Hạnh phúc", 26, b = true, u = true), "center", after = 0))
        }
        val body = buildString {
            append(table(listOf(3800, 5555), listOf(left, right)))
            if (!m.chinhThuc) append(p(run("DỰ THẢO", 26, b = true, color = RED), "right", before = 120, after = 0))
            append(p(run("BIÊN BẢN", 28, b = true), "center", before = 240, after = 0))
            append(p(runs(m.tenCuocHop, 28, b = true), "center", after = 240))
            m.blocks.filter { it.text.isNotBlank() }.forEach { blk ->
                when (blk.kind) {
                    BlockKind.DE_MUC -> append(p(runs(blk.text, b = true), indent = 567, keep = true))
                    BlockKind.MUC_NHO -> append(p(runs(blk.text, b = true), indent = 567, keep = true))
                    BlockKind.DOAN, BlockKind.GACH -> append(p(runs(blk.text), indent = 567))
                    BlockKind.BANG -> { append(p(runs(blk.text, b = true), indent = 567, keep = true)); append(taskTable(m)) }
                }
            }
            val ky = { chuc: String, ten: String ->
                p(run(chuc, 26, b = true), "center", after = 0) + p(run("(Ký, ghi rõ họ tên)", 26, i = true), "center", after = 1200) +
                    p(if (ten.isBlank()) run(Minutes.THIEU, 26, b = true, color = RED) else run(ten, 26, b = true), "center", after = 0)
            }
            append(p("", after = 120))
            append(table(listOf(4677, 4678), listOf(ky("THƯ KÝ", m.thuKy), ky("CHỦ TỌA", m.chuToa))))
            append(p(run("CÁC THÀNH VIÊN KHÁC", 26, b = true), "center", before = 360, after = 0))
            append(p(run("(Ký, ghi rõ họ tên)", 26, i = true), "center", after = 1200))
            append(p(run("Nơi nhận:", 24, b = true, i = true), "left", before = 240, after = 0))
            m.noiNhan.forEach { append(p(run("- $it", 22), "left", after = 0)) }
        }
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><w:body>$body<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1134" w:right="851" w:bottom="1134" w:left="1701" w:header="567" w:footer="567" w:gutter="0"/></w:sectPr></w:body></w:document>"""
    }

    private const val CONTENT_TYPES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/><Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/><Override PartName="/word/settings.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml"/></Types>"""
    private const val RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>"""
    private const val DOC_RELS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/settings" Target="settings.xml"/></Relationships>"""
    private const val SETTINGS = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:settings xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:defaultTabStop w:val="720"/><w:compat><w:compatSetting w:name="compatibilityMode" w:uri="http://schemas.microsoft.com/office/word" w:val="15"/></w:compat></w:settings>"""
    private const val STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman" w:eastAsia="Times New Roman" w:cs="Times New Roman"/><w:sz w:val="26"/><w:szCs w:val="26"/><w:lang w:val="vi-VN"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after="120" w:line="288" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults><w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/></w:style></w:styles>"""
}
