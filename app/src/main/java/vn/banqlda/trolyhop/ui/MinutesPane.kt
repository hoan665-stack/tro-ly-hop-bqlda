package vn.banqlda.trolyhop.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import vn.banqlda.trolyhop.data.Block
import vn.banqlda.trolyhop.data.BlockKind
import vn.banqlda.trolyhop.data.Jobs
import vn.banqlda.trolyhop.data.Meeting
import vn.banqlda.trolyhop.data.Minutes
import vn.banqlda.trolyhop.export.DocxWriter
import java.io.File

/** Tô đỏ chỗ "[cần bổ sung]" ngay trong ô sửa. */
private object DoChoThieu : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val s = text.text
        val out = buildAnnotatedString {
            append(s)
            var i = s.indexOf(Minutes.THIEU)
            while (i >= 0) { addStyle(SpanStyle(color = Color(0xFFC00000), fontWeight = FontWeight.Bold), i, i + Minutes.THIEU.length); i = s.indexOf(Minutes.THIEU, i + 1) }
        }
        return TransformedText(out, OffsetMapping.Identity)
    }
}

/** Thẻ Tóm tắt (tab = 1) và Biên bản (tab = 2) của một cuộc họp. */
@Composable
fun MinutesPane(m: Meeting, tab: Int, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val ai by Jobs.ai.collectAsState()
    var mins by remember(m.id, ai, m.speakers) { mutableStateOf(Minutes.load(m.id)) }
    var thongBao by remember { mutableStateOf<String?>(null) }
    val dangSoan = ai.running && ai.meetingId == m.id

    Column(Modifier.fillMaxSize()) {
        if (dangSoan) Column(Modifier.padding(16.dp)) {
            Text(ai.stage.ifBlank { "Gemini đang soạn biên bản" } + if (ai.progress >= 0f) ": ${(ai.progress * 100).toInt()}%" else "", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            if (ai.progress >= 0f) LinearProgressIndicator(progress = { ai.progress }, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)), color = Mau.Thep, trackColor = Mau.Vien)
            else LinearProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)), color = Mau.Thep, trackColor = Mau.Vien)
            var bayGio by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(ai.startedAt) { while (true) { bayGio = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) } }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Text("Đã chờ ${vn.banqlda.trolyhop.data.Meeting.fmt((bayGio - ai.startedAt) / 1000f)}. Cuộc họp 1 giờ thường mất vài phút; anh có thể rời màn hình này.", style = MaterialTheme.typography.bodySmall, color = Mau.MucPhu, modifier = Modifier.weight(1f))
                TextButton(onClick = { Jobs.cancelAi() }) { Text("Hủy", fontFamily = BeVietnam, color = Mau.Do) }
            }
        }
        if (ai.meetingId == m.id && !ai.running) (ai.error ?: ai.note)?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = if (ai.error != null) Mau.Do else Mau.XanhLa, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            if (ai.error?.contains("Cài đặt") == true) TextButton(onClick = onSettings, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Mở Cài đặt", fontFamily = BeVietnam) }
        }
        thongBao?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Mau.XanhLa, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }

        val cur = mins
        if (cur == null) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Chưa có biên bản", style = MaterialTheme.typography.titleMedium)
                Text("Gemini nghe lại toàn bộ file ghi âm, gỡ băng, tách từng người nói, rồi soạn tóm tắt và biên bản theo Mẫu 1.9 NĐ 30/2020 kèm bảng phân công. Anh sửa trực tiếp trên tờ biên bản trước khi xuất Word.", style = MaterialTheme.typography.bodyMedium, color = Mau.MucPhu)
                Text("Gói Gemini miễn phí cho phép Google dùng nội dung gửi lên. Không dùng cho cuộc họp có nội dung mật.", style = MaterialTheme.typography.bodySmall, color = Mau.Do)
            }
        } else if (tab == 1) {
            LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { Text(cur.tomTat.ifBlank { "Chưa có tóm tắt." }, style = MaterialTheme.typography.bodyLarge) }
                if (cur.tomTatNguoi.isNotEmpty()) {
                    item { Text("Ý kiến từng người", style = MaterialTheme.typography.titleMedium) }
                    itemsIndexed(cur.tomTatNguoi) { _, t ->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).padding(12.dp)) {
                            Text(t.nguoi, style = MaterialTheme.typography.titleSmall, color = Mau.Thep)
                            Text(t.tomTat, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                item { Text("Phân công công việc (${cur.ketLuan.size})", style = MaterialTheme.typography.titleMedium) }
                itemsIndexed(cur.ketLuan) { i, k ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("${i + 1}. ${k.noiDung}", style = MaterialTheme.typography.titleSmall)
                        Text("Thực hiện: ${k.thucHien.ifBlank { "?" }}" + (if (k.phoiHop.isNotBlank()) ", phối hợp: ${k.phoiHop}" else ""), style = MaterialTheme.typography.bodySmall)
                        Text("Hạn: ${k.han.ifBlank { "?" }}", style = MaterialTheme.typography.bodySmall, color = if (k.han.isBlank() || k.han == "?") Mau.Do else Mau.MucPhu)
                    }
                }
                if (cur.canhBao.isNotEmpty()) {
                    item { Text("Cần kiểm tra lại", style = MaterialTheme.typography.titleMedium, color = Color(0xFF7A5A00)) }
                    itemsIndexed(cur.canhBao) { _, c -> Text("- $c", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Mau.VangNhat).padding(10.dp).fillMaxWidth()) }
                }
            }
        } else {
            Sheet(cur, Modifier.weight(1f)) { mins = it; Minutes.save(m.id, it) }
        }

        // Thanh lệnh
        Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val khongGui = remember(ai) { vn.banqlda.trolyhop.data.AppSettings(ctx).khongGuiRaNgoai }
            if (cur == null && khongGui) Button(onClick = { Jobs.blankMinutes(ctx, m.id) }, modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Mau.Vang, contentColor = Mau.Muc)) {
                Text("Lập biên bản trên máy", fontFamily = BeVietnam, fontWeight = FontWeight.Bold)
            } else if (cur == null) Button(onClick = { Jobs.geminiFromAudio(ctx, m.id) }, enabled = !ai.running, modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Mau.Vang, contentColor = Mau.Muc)) {
                Text("Gemini nghe lại và soạn biên bản", fontFamily = BeVietnam, fontWeight = FontWeight.Bold)
            } else {
                var menu by remember { mutableStateOf(false) }
                Box {
                    OutlinedButton(onClick = { menu = true }, enabled = !ai.running, modifier = Modifier.height(52.dp), shape = RoundedCornerShape(14.dp)) { Text("Thêm", fontFamily = BeVietnam, fontWeight = FontWeight.SemiBold) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Copy biên bản", fontFamily = BeVietnam) }, onClick = { menu = false
                            (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("Biên bản", cur.plainText()))
                            thongBao = "Đã copy biên bản, anh dán vào Zalo hoặc email" })
                        DropdownMenuItem(text = { Text("Tải file ghi âm", fontFamily = BeVietnam) }, onClick = { menu = false; thongBao = "Đang chuẩn bị file ghi âm"; vn.banqlda.trolyhop.App.scope.launch(kotlinx.coroutines.Dispatchers.IO) { thongBao = taiGhiAm(ctx, m) } })
                        DropdownMenuItem(text = { Text("Gemini nghe lại và soạn lại", fontFamily = BeVietnam) }, onClick = { menu = false; Jobs.geminiFromAudio(ctx, m.id) })
                        DropdownMenuItem(text = { Text("Soạn lại từ lời thoại đã sửa", fontFamily = BeVietnam) }, onClick = { menu = false; Jobs.composeMinutes(ctx, m.id) })
                        DropdownMenuItem(text = { Text("Lập lại biên bản trên máy", fontFamily = BeVietnam) }, onClick = { menu = false; Jobs.blankMinutes(ctx, m.id); mins = Minutes.load(m.id) })
                    }
                }
            }
            if (cur != null) Button(
                onClick = { thongBao = xuatWord(ctx, m, cur) },
                modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Mau.Vang, contentColor = Mau.Muc),
            ) { Text("Xuất Word", fontFamily = BeVietnam, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun Sheet(m: Minutes, modifier: Modifier, onChange: (Minutes) -> Unit) {
    val t = TextStyle(fontFamily = TimesLike, fontSize = 13.sp, lineHeight = 19.sp, color = Color.Black)
    LazyColumn(modifier.background(Color(0xFFD9DCD6)), contentPadding = PaddingValues(14.dp)) {
        item {
            Column(Modifier.fillMaxWidth().shadow(4.dp).background(Color.White).padding(start = 26.dp, end = 14.dp, top = 22.dp, bottom = 8.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(0.42f), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (m.coQuanChuQuan.isNotBlank()) Text(m.coQuanChuQuan.uppercase(), style = t.copy(fontSize = 9.sp, lineHeight = 12.sp), textAlign = TextAlign.Center)
                        Text(m.tenBan.uppercase(), style = t.copy(fontSize = 9.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold), textAlign = TextAlign.Center)
                        Box(Modifier.padding(top = 2.dp).width(46.dp).height(1.dp).background(Color.Black))
                        Text("Số: ${m.so}", style = t.copy(fontSize = 10.sp), modifier = Modifier.padding(top = 6.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(0.58f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM", style = t.copy(fontSize = 9.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold), textAlign = TextAlign.Center)
                        Text("Độc lập - Tự do - Hạnh phúc", style = t.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline))
                    }
                }
                if (!m.chinhThuc) Text("DỰ THẢO", style = t.copy(fontWeight = FontWeight.Bold, color = Color(0xFFC00000), fontSize = 11.sp), modifier = Modifier.align(Alignment.End).padding(top = 6.dp))
                Text("BIÊN BẢN", style = t.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp), modifier = Modifier.fillMaxWidth().padding(top = 14.dp), textAlign = TextAlign.Center)
                BasicTextField(value = m.tenCuocHop, onValueChange = { onChange(m.copy(tenCuocHop = it)) }, textStyle = t.copy(fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
                    cursorBrush = SolidColor(Mau.Thep), modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp))
            }
        }
        itemsIndexed(m.blocks) { i, b ->
            if (b.kind == BlockKind.BANG) {
                Column(Modifier.fillMaxWidth().background(Color.White).padding(start = 26.dp, end = 14.dp, bottom = 6.dp)) {
                    Text(b.text, style = t.copy(fontWeight = FontWeight.Bold, textIndent = TextIndent(firstLine = 16.sp)))
                    Row(Modifier.fillMaxWidth().border(0.5.dp, Color.Black).padding(4.dp)) {
                        listOf("TT" to 0.08f, "Nội dung" to 0.42f, "Thực hiện" to 0.28f, "Hạn" to 0.22f).forEach { (h, w) -> Text(h, style = t.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold), modifier = Modifier.weight(w)) }
                    }
                    m.ketLuan.forEachIndexed { k, c ->
                        Row(Modifier.fillMaxWidth().border(0.5.dp, Color.Black).padding(4.dp)) {
                            listOf("${k + 1}" to 0.08f, c.noiDung to 0.42f, c.thucHien.ifBlank { "?" } to 0.28f, c.han.ifBlank { "?" } to 0.22f).forEach { (v, w) ->
                                Text(v, style = t.copy(fontSize = 10.sp, lineHeight = 13.sp, color = if (v == "?") Color(0xFFC00000) else Color.Black), modifier = Modifier.weight(w))
                            }
                        }
                    }
                    Text("Bảng dựng từ các kết luận. Sửa ở thẻ Tóm tắt hoặc soạn lại.", style = t.copy(fontSize = 9.sp, fontStyle = FontStyle.Italic, color = Color.Gray))
                }
                return@itemsIndexed
            }
            val st = when (b.kind) {
                BlockKind.DE_MUC, BlockKind.MUC_NHO -> t.copy(fontWeight = FontWeight.Bold)
                else -> t.copy(textAlign = TextAlign.Justify)
            }.copy(textIndent = TextIndent(firstLine = 16.sp))
            Box(Modifier.fillMaxWidth().background(Color.White).padding(start = 26.dp, end = 14.dp, bottom = 4.dp)) {
                BasicTextField(
                    value = b.text,
                    onValueChange = { v -> onChange(m.copy(blocks = m.blocks.toMutableList().also { it[i] = Block(b.kind, v) })) },
                    textStyle = st, cursorBrush = SolidColor(Mau.Thep), visualTransformation = DoChoThieu, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item {
            Column(Modifier.fillMaxWidth().background(Color.White).padding(start = 26.dp, end = 14.dp, top = 16.dp, bottom = 22.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    listOf("THƯ KÝ" to m.thuKy, "CHỦ TỌA" to m.chuToa).forEach { (chuc, ten) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(chuc, style = t.copy(fontWeight = FontWeight.Bold))
                            Text("(Ký, ghi rõ họ tên)", style = t.copy(fontStyle = FontStyle.Italic))
                            Spacer(Modifier.height(36.dp))
                            Text(ten.ifBlank { Minutes.THIEU }, style = t.copy(fontWeight = FontWeight.Bold, color = if (ten.isBlank()) Color(0xFFC00000) else Color.Black))
                        }
                    }
                }
                Text("CÁC THÀNH VIÊN KHÁC", style = t.copy(fontWeight = FontWeight.Bold), modifier = Modifier.fillMaxWidth().padding(top = 18.dp), textAlign = TextAlign.Center)
                Text("(Ký, ghi rõ họ tên)", style = t.copy(fontStyle = FontStyle.Italic), modifier = Modifier.fillMaxWidth().padding(bottom = 30.dp), textAlign = TextAlign.Center)
                Text("Nơi nhận:", style = t.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic), modifier = Modifier.padding(top = 14.dp))
                m.noiNhan.forEach { Text("- $it", style = t.copy(fontSize = 11.sp)) }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = m.chinhThuc, onCheckedChange = { onChange(m.copy(chinhThuc = it)) })
                Spacer(Modifier.width(10.dp))
                Text(if (m.chinhThuc) "Bản chính thức (đã bỏ chữ DỰ THẢO)" else "Đang là dự thảo. Gạt sang khi đã duyệt xong", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { onChange(m.copy(blocks = m.blocks + Block(BlockKind.DOAN, ""))) }) { Text("Thêm đoạn", fontFamily = BeVietnam) }
        }
    }
}

/** Ghi Word vào Tải xuống/Tro ly hop và mở bảng chia sẻ (Zalo, email, Drive...). */
private fun xuatWord(ctx: Context, meeting: Meeting, m: Minutes): String {
    val ten = "Bien-ban-" + meeting.title.replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-') + ".docx"
    val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
    val f = File(dir, ten)
    DocxWriter.write(m, f)
    val luu = runCatching {
        val cv = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, ten)
            put(MediaStore.Downloads.MIME_TYPE, "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/Tro ly hop")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)!!
        ctx.contentResolver.openOutputStream(uri)!!.use { o -> f.inputStream().use { it.copyTo(o) } }
    }.isSuccess
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND)
        .setType("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Gửi biên bản"))
    return if (luu) "Đã lưu $ten vào thư mục Tải xuống/Tro ly hop" else "Đã tạo $ten"
}

/** Lưu file ghi âm (đã nén AAC, nhẹ) vào Tải xuống/Tro ly hop và mở bảng chia sẻ. */
private fun taiGhiAm(ctx: Context, m: Meeting): String = runCatching {
    val src = Jobs.compressed(ctx, m)
    val ten = "Ghi-am-" + m.title.replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-') + ".aac"
    val cv = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, ten); put(MediaStore.Downloads.MIME_TYPE, "audio/aac"); put(MediaStore.Downloads.RELATIVE_PATH, "Download/Tro ly hop")
    }
    val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)!!
    ctx.contentResolver.openOutputStream(uri)!!.use { o -> src.inputStream().use { it.copyTo(o) } }
    "Đã lưu $ten vào thư mục Tải xuống/Tro ly hop"
}.getOrElse { "Chưa lưu được file ghi âm: ${it.message}" }
