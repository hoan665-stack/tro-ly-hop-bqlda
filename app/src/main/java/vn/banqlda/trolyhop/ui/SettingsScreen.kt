package vn.banqlda.trolyhop.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import vn.banqlda.trolyhop.ai.GeminiAi
import vn.banqlda.trolyhop.data.AppSettings

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val s = remember { AppSettings(ctx) }
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf("") }
    var coKhoa by remember { mutableStateOf(s.hasKey) }
    var model by remember { mutableStateOf(s.model) }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var kq by remember { mutableStateOf<String?>(null) }
    var dangKt by remember { mutableStateOf(false) }
    val f = remember { mutableStateMapOf(
        "cqcq" to s.coQuanChuQuan, "ban" to s.tenBan, "kyhieu" to s.kyHieu, "diadiem" to s.diaDiem,
        "chutri" to s.chuTri, "chutri_cv" to s.chuTriChucVu, "thuky" to s.thuKy, "thuky_cv" to s.thuKyChucVu, "noinhan" to s.noiNhan, "loaihop" to s.loaiHop, "thanhphan" to s.thanhPhan,
    ) }
    var daLuu by remember { mutableStateOf(false) }
    var khongGui by remember { mutableStateOf(s.khongGuiRaNgoai) }

    Column(Modifier.fillMaxSize().background(Mau.Nen).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ChevronLeft, "Quay lại") }
            Text("Cài đặt", style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (khongGui) Mau.VangNhat else androidx.compose.ui.graphics.Color.White).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Không gửi ra ngoài", style = MaterialTheme.typography.titleSmall)
                    Text("Bật cho cuộc họp có thông tin công vụ hoặc mật. App chỉ ghi âm và chép lời ngay trên máy, không gửi gì cho Gemini. Biên bản được lập ngay trên máy từ lời thoại: thành phần, chủ trì, kết luận; chỗ thiếu thư ký điền tay.", style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.width(8.dp))
                Switch(checked = khongGui, onCheckedChange = { khongGui = it; s.khongGuiRaNgoai = it })
            }
            Text("Khóa Gemini API", style = MaterialTheme.typography.titleSmall)
            Text("Lấy khóa miễn phí tại Google AI Studio, mục Get API key, rồi dán vào ô dưới. Khóa được mã hóa và chỉ lưu trên máy này.", style = MaterialTheme.typography.bodySmall)
            Text("Gói miễn phí cho phép Google dùng nội dung gửi lên và người của Google có thể đọc. Nếu đơn vị cần, có thể bật thanh toán cho khóa trong AI Studio để dùng gói trả phí.", style = MaterialTheme.typography.bodySmall, color = Mau.Do)
            Text("Mở Google AI Studio", color = Mau.Thep, style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.clickable { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))) }.padding(vertical = 6.dp))
            OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text(if (coKhoa) "Đã có khóa. Dán khóa mới để thay" else "Dán khóa vào đây", fontFamily = BeVietnam) },
                singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (key.isNotBlank()) { s.apiKey = key; coKhoa = true; key = "" }
                    val k = s.apiKey
                    if (k.isBlank()) { kq = "Chưa có khóa"; return@Button }
                    dangKt = true; kq = null
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { GeminiAi.listModels(k) } }
                        dangKt = false
                        r.onSuccess { list -> models = list; kq = "Khóa dùng được. Có ${list.size} mô hình." }.onFailure { kq = it.message }
                    }
                }, enabled = !dangKt, shape = RoundedCornerShape(12.dp)) { Text(if (dangKt) "Đang kiểm tra" else "Lưu và kiểm tra khóa", fontFamily = BeVietnam) }
                if (coKhoa) OutlinedButton(onClick = { s.apiKey = ""; coKhoa = false; kq = "Đã xóa khóa" }, shape = RoundedCornerShape(12.dp)) { Text("Xóa khóa", fontFamily = BeVietnam) }
            }
            kq?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = if (it.startsWith("Khóa dùng được")) Mau.XanhLa else Mau.Do) }

            Text("Mô hình soạn biên bản", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(value = model, onValueChange = { model = it; s.model = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("Tên mô hình (để trống: app tự chọn)", fontFamily = BeVietnam) })
            if (models.isNotEmpty()) FlowList(models.filter { it.contains("flash") || it.contains("pro") }.take(12), model) { model = it; s.model = it }

            HorizontalDivider(color = Mau.Vien)
            Text("Thông tin đầu biên bản", style = MaterialTheme.typography.titleSmall)
            listOf(
                "cqcq" to "Cơ quan chủ quản (vd UBND TỈNH THÁI NGUYÊN)", "ban" to "Tên cơ quan, đơn vị (vd SỞ XÂY DỰNG)", "kyhieu" to "Ký hiệu số biên bản (vd BB-SXD)",
                "diadiem" to "Địa điểm họp thường lệ", "chutri" to "Chủ trì: họ tên", "chutri_cv" to "Chủ trì: chức vụ",
                "thuky" to "Thư ký: họ tên", "thuky_cv" to "Thư ký: chức vụ",
            ).forEach { (k, nhan) ->
                OutlinedTextField(value = f[k] ?: "", onValueChange = { f[k] = it; daLuu = false }, singleLine = true, label = { Text(nhan, fontFamily = BeVietnam) }, modifier = Modifier.fillMaxWidth())
            }
            OutlinedTextField(value = f["thanhphan"] ?: "", onValueChange = { f["thanhphan"] = it; daLuu = false }, label = { Text("Thành phần tham dự thường lệ (mỗi dòng một đơn vị hoặc người)", fontFamily = BeVietnam) }, supportingText = { Text("Đưa vào biên bản khi cuộc họp không giới thiệu đủ. Mỗi dòng: Đơn vị: Họ tên, chức vụ; Họ tên, chức vụ. Vd: Văn phòng: Nguyễn Văn A, Chánh Văn phòng", fontFamily = BeVietnam) }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            OutlinedTextField(value = f["noinhan"] ?: "", onValueChange = { f["noinhan"] = it; daLuu = false }, label = { Text("Nơi nhận (mỗi dòng một nơi)", fontFamily = BeVietnam) }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            OutlinedTextField(value = f["loaihop"] ?: "", onValueChange = { f["loaihop"] = it; daLuu = false }, label = { Text("Các loại họp ở trang chủ (mỗi dòng một loại)", fontFamily = BeVietnam) }, modifier = Modifier.fillMaxWidth(), minLines = 3)
            Spacer(Modifier.height(8.dp))
        }
        Button(onClick = {
            s.coQuanChuQuan = f["cqcq"] ?: ""; s.tenBan = f["ban"] ?: ""; s.kyHieu = f["kyhieu"] ?: ""; s.diaDiem = f["diadiem"] ?: ""
            s.chuTri = f["chutri"] ?: ""; s.chuTriChucVu = f["chutri_cv"] ?: ""; s.thuKy = f["thuky"] ?: ""; s.thuKyChucVu = f["thuky_cv"] ?: ""; s.noiNhan = f["noinhan"] ?: ""; s.loaiHop = f["loaihop"] ?: ""; s.thanhPhan = f["thanhphan"] ?: ""
            daLuu = true
        }, modifier = Modifier.fillMaxWidth().padding(16.dp).height(52.dp), shape = RoundedCornerShape(14.dp)) { Text(if (daLuu) "Đã lưu" else "Lưu thông tin", fontFamily = BeVietnam) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowList(items: List<String>, chon: String, onPick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { m ->
            Text(m, style = MaterialTheme.typography.labelMedium, color = if (m == chon) androidx.compose.ui.graphics.Color.White else Mau.Muc,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (m == chon) Mau.Thep else Mau.Vien).clickable { onPick(m) }.padding(horizontal = 10.dp, vertical = 8.dp))
        }
    }
}
