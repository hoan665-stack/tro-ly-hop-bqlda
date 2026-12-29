package vn.banqlda.trolyhop.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.banqlda.trolyhop.asr.AsrEngine
import vn.banqlda.trolyhop.asr.EngineState
import vn.banqlda.trolyhop.data.Jobs
import vn.banqlda.trolyhop.data.Meeting
import vn.banqlda.trolyhop.data.MeetingStore
import vn.banqlda.trolyhop.record.RecordingService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val LoaiHop = listOf("Giao ban hiện trường", "Giao ban Ban", "Xử lý vướng mắc", "GPMB")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(onRecord: () -> Unit, onOpen: (String) -> Unit, onDictionary: () -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val meetings by MeetingStore.all.collectAsState()
    val engine by AsrEngine.state.collectAsState()
    val live by RecordingService.live.collectAsState()
    var loai by rememberSaveable { mutableStateOf(LoaiHop[0]) }
    var thongBao by remember { mutableStateOf<String?>(null) }
    val ngay = remember { SimpleDateFormat("dd/MM", Locale("vi")).format(Date()) }

    val xinQuyen = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { kq ->
        if (kq[Manifest.permission.RECORD_AUDIO] == true) {
            RecordingService.start(ctx, "$loai $ngay", loai); onRecord()
        } else thongBao = "Cần cho phép dùng micro để ghi âm. Anh mở lại và chọn Cho phép."
    }
    val chonFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { onOpen(Jobs.importFile(ctx, uri, "$loai $ngay", loai)) }
            .onFailure { thongBao = "Không mở được file: ${it.message}" }
    }

    Column(Modifier.fillMaxSize().background(Mau.Nen).statusBarsPadding()) {
        Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(SimpleDateFormat("EEEE, dd/MM/yyyy", Locale("vi")).format(Date()).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall)
                Text("Cuộc họp", style = MaterialTheme.typography.headlineLarge)
            }
            IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Cài đặt", tint = Mau.Muc) }
        }

        // Có bản mới: tải và mở trình cài đặt của Android
        val up by vn.banqlda.trolyhop.update.Updater.state.collectAsState()
        if (up.newVersion > 0) Row(
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Mau.VangNhat).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("Có bản mới số ${up.newVersion}", style = MaterialTheme.typography.titleSmall)
                Text(when {
                    up.error != null -> up.error!!
                    up.downloading -> "Đang tải ${(up.progress * 100).toInt()}% của ${up.sizeMb} MB"
                    up.ready != null -> "Đã tải xong. Bấm Cài đặt, rồi chọn Cập nhật"
                    else -> "${up.sizeMb} MB, giữ nguyên các cuộc họp đã lưu"
                }, style = MaterialTheme.typography.bodySmall)
            }
            Button(onClick = { if (up.ready != null) vn.banqlda.trolyhop.update.Updater.install(ctx) else vn.banqlda.trolyhop.update.Updater.download(ctx) },
                enabled = !up.downloading, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Mau.Thep)) {
                Text(if (up.ready != null) "Cài đặt" else "Cập nhật", fontFamily = BeVietnam)
            }
        }

        // Khối ghi âm
        Column(
            Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(28.dp)).background(Mau.Thep).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(
                    Modifier.size(104.dp).clip(CircleShape).background(Mau.Vang.copy(alpha = 0.18f)).padding(8.dp)
                        .clip(CircleShape).background(Mau.Vang)
                        .clickable(role = Role.Button, onClickLabel = "Bắt đầu ghi âm") {
                            if (live.active) onRecord()
                            else {
                                val q = mutableListOf(Manifest.permission.RECORD_AUDIO)
                                if (Build.VERSION.SDK_INT >= 33) q += Manifest.permission.POST_NOTIFICATIONS
                                xinQuyen.launch(q.toTypedArray())
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Mic, contentDescription = "Bắt đầu ghi âm", tint = Mau.Muc, modifier = Modifier.size(36.dp)) }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (live.active) "Đang ghi, mở lại" else "Bắt đầu ghi âm", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Text(
                        when (val e = engine) {
                            is EngineState.Preparing -> e.message
                            is EngineState.Failed -> "Mô hình lỗi: ${e.message}"
                            else -> "Chữ hiện ngay khi đang họp. Chép lời trên máy, không cần mạng."
                        },
                        style = MaterialTheme.typography.bodySmall, color = Mau.ChuSang,
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LoaiHop.forEach { l ->
                    val chon = l == loai
                    Box(
                        Modifier.height(40.dp).clip(RoundedCornerShape(20.dp))
                            .then(if (chon) Modifier.background(Mau.Vang) else Modifier.border(1.dp, Mau.VienToi, RoundedCornerShape(20.dp)))
                            .clickable(role = Role.RadioButton) { loai = l }.padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(l, fontSize = 13.sp, fontWeight = if (chon) FontWeight.SemiBold else FontWeight.Normal, color = if (chon) Mau.Muc else Color.White, fontFamily = BeVietnam) }
                }
            }
            OutlinedButton(
                onClick = { chonFile.launch(arrayOf("audio/*", "video/mp4")) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Mau.VienToi),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDCE5EC)),
            ) { Icon(Icons.Rounded.UploadFile, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Chọn file ghi âm có sẵn", fontFamily = BeVietnam) }
        }

        thongBao?.let { Text(it, color = Mau.Do, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) }

        Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Gần đây", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onDictionary) { Icon(Icons.Rounded.AutoStories, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Từ điển", fontFamily = BeVietnam) }
        }
        if (meetings.isEmpty()) {
            Text("Chưa có cuộc họp nào. Bấm nút vàng để ghi, hoặc chọn file ghi âm có sẵn.", style = MaterialTheme.typography.bodyMedium, color = Mau.MucPhu, modifier = Modifier.padding(20.dp))
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(meetings, key = { it.id }) { m -> MeetingRow(m) { onOpen(m.id) } }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun MeetingRow(m: Meeting, onClick: () -> Unit) {
    val d = Date(m.createdAt)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.width(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(SimpleDateFormat("dd", Locale("vi")).format(d), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = BeVietnam, lineHeight = 20.sp)
            Text("Th" + SimpleDateFormat("M", Locale("vi")).format(d), style = MaterialTheme.typography.bodySmall)
        }
        Column(Modifier.weight(1f)) {
            Text(m.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val kl = m.segments.count { it.mark != null }
            Text("${Meeting.fmt(m.durationSec)}, ${m.segments.size} câu" + (if (kl > 0) ", $kl dấu" else ""), style = MaterialTheme.typography.bodySmall)
        }
        Text(
            if (m.segments.isEmpty()) "Đang chép" else "Có lời thoại",
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = BeVietnam,
            color = if (m.segments.isEmpty()) Color(0xFF7A5A00) else Mau.XanhLa,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (m.segments.isEmpty()) Mau.VangNhat else Mau.XanhLaNhat).padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
    HorizontalDivider(color = Mau.Vien)
}
