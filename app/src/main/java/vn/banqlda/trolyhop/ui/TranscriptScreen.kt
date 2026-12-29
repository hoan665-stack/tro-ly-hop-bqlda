package vn.banqlda.trolyhop.ui

import androidx.compose.foundation.rememberScrollState

import androidx.compose.foundation.horizontalScroll

import android.content.Intent
import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.DeleteOutline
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
import androidx.core.content.FileProvider
import kotlinx.coroutines.delay
import vn.banqlda.trolyhop.data.Jobs
import vn.banqlda.trolyhop.data.MarkKind
import vn.banqlda.trolyhop.data.Meeting
import vn.banqlda.trolyhop.data.MeetingStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TranscriptScreen(id: String, onBack: () -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val all by MeetingStore.all.collectAsState()
    val m = all.firstOrNull { it.id == id }
    val job by Jobs.state.collectAsState()
    if (m == null) { Box(Modifier.fillMaxSize().background(Mau.Nen), contentAlignment = Alignment.Center) { Text("Không thấy cuộc họp") }; return }

    val coAmThanh = MeetingStore.audio(m).exists()
    val player = remember(id, m.durationSec, coAmThanh) { runCatching { MediaPlayer().apply { setDataSource(MeetingStore.audio(m).path); prepare() } }.getOrNull() }
    DisposableEffect(player) { onDispose { player?.release() } }
    var playing by remember { mutableStateOf(false) }
    var pos by remember { mutableFloatStateOf(0f) }
    var stopAt by remember { mutableFloatStateOf(-1f) }
    LaunchedEffect(playing) {
        while (playing && player != null) {
            pos = player.currentPosition / 1000f
            if (stopAt > 0 && pos >= stopAt) { player.pause(); playing = false; stopAt = -1f }
            delay(100)
        }
    }
    fun playFrom(t: Float, until: Float = -1f) { player ?: return; player.seekTo((t * 1000).toInt()); player.start(); stopAt = until; playing = true }

    var sua by remember { mutableIntStateOf(-1) }
    var nhap by remember { mutableStateOf("") }
    val dur = m.durationSec.coerceAtLeast(0.1f)
    val dangChep = job.running && job.meetingId == id
    var tab by rememberSaveable(id) { mutableIntStateOf(if (Jobs.ai.value.running && Jobs.ai.value.meetingId == id) 2 else 0) }
    var doiTen by remember { mutableStateOf<String?>(null) }
    var hoiXoa by remember { mutableStateOf(false) }
    var tenMoi by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(Mau.Nen).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ChevronLeft, "Quay lại") }
            Column(Modifier.weight(1f)) {
                Text(m.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(SimpleDateFormat("EEEE dd/MM, HH:mm", Locale("vi")).format(Date(m.createdAt)).replaceFirstChar { it.uppercase() } + ", " + Meeting.fmt(m.durationSec), style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = {
                val f = File(ctx.cacheDir, "share").apply { mkdirs() }.let { File(it, "loi-thoai.txt") }
                f.writeText(m.plainText())
                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TEXT, m.plainText()).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Gửi lời thoại"))
            }) { Icon(Icons.Rounded.Share, "Gửi lời thoại") }
            IconButton(onClick = { hoiXoa = true }) { Icon(Icons.Rounded.DeleteOutline, "Xóa file ghi âm", tint = Mau.Do) }
        }

        // Thẻ chuyển: Lời thoại, Tóm tắt, Biên bản
        Row(Modifier.padding(horizontal = 16.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFE3E6E1)).padding(4.dp)) {
            listOf("Lời thoại", "Tóm tắt", "Biên bản").forEachIndexed { k, t ->
                val on = k == tab
                Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp)).background(if (on) Color.White else Color.Transparent).clickable(role = Role.Tab) { tab = k }, contentAlignment = Alignment.Center) {
                    Text(t, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, color = if (on) Mau.Muc else Mau.MucPhu, fontFamily = BeVietnam)
                }
            }
        }

        if (tab != 0) { Spacer(Modifier.height(8.dp)); MinutesPane(m, tab, onSettings); return@Column }

        // Thanh nghe lại, vạch vàng là chỗ đã đánh dấu
        Row(
            Modifier.padding(16.dp, 12.dp).clip(RoundedCornerShape(18.dp)).background(Mau.Thep).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(Mau.Vang).clickable(role = Role.Button) {
                if (playing) { player?.pause(); playing = false } else playFrom(pos)
            }, contentAlignment = Alignment.Center) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Dừng nghe" else "Nghe", tint = Mau.Muc) }
            Column(Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth().height(24.dp), contentAlignment = Alignment.CenterStart) {
                    Slider(value = (pos / dur).coerceIn(0f, 1f), onValueChange = { pos = it * dur; player?.seekTo((pos * 1000).toInt()) },
                        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Mau.VienToi), modifier = Modifier.fillMaxWidth())
                }
                Row { Text(Meeting.fmt(pos), fontSize = 12.sp, color = Mau.ChuSang, fontFamily = BeVietnam); Spacer(Modifier.weight(1f)); Text("${m.segments.count { it.mark != null }} chỗ đánh dấu", fontSize = 12.sp, color = Mau.ChuSang, fontFamily = BeVietnam); Spacer(Modifier.weight(1f)); Text(Meeting.fmt(dur), fontSize = 12.sp, color = Mau.ChuSang, fontFamily = BeVietnam) }
            }
        }

        if (dangChep) Column(Modifier.padding(horizontal = 16.dp)) {
            Text("Đang chép lời kỹ: ${(job.progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(progress = { job.progress }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)), color = Mau.Thep, trackColor = Mau.Vien)
        }
        if (job.meetingId == id && !job.running) (job.result ?: job.error)?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = if (job.error != null) Mau.Do else Mau.XanhLa, modifier = Modifier.padding(horizontal = 16.dp))
        }

        val nhan = m.speakerLabels()
        if (nhan.isNotEmpty()) Column(Modifier.padding(horizontal = 16.dp)) {
            Text("Người nói: chạm để gõ tên thật, tên được thay trong cả biên bản", style = MaterialTheme.typography.bodySmall, color = Mau.MucPhu)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                nhan.forEachIndexed { k, l ->
                    Text(m.speakerName(l), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = BeVietnam, color = Color.White,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(mauNguoi(k)).clickable(role = Role.Button) { doiTen = l; tenMoi = m.speakers[l] ?: "" }.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
        }

        LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            if (m.segments.isEmpty() && !dangChep) item { Text("Chưa có lời thoại. Bấm Chép lời kỹ để chép.", color = Mau.MucPhu, modifier = Modifier.padding(vertical = 16.dp)) }
            itemsIndexed(m.segments) { i, seg ->
                val dangNghe = playing && pos >= seg.start && pos < seg.end
                if (i == sua) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 8.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).border(2.dp, Mau.Thep, RoundedCornerShape(16.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(Meeting.fmt(seg.start), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Mau.Thep, fontFamily = BeVietnam)
                            // Chạm để đổi loại dấu: không dấu > Kết luận > Giao việc > Ghi chú
                            val ke = when (seg.mark) { null -> MarkKind.KET_LUAN; MarkKind.KET_LUAN -> MarkKind.GIAO_VIEC; MarkKind.GIAO_VIEC -> MarkKind.GHI_CHU; MarkKind.GHI_CHU -> null }
                            Text(seg.mark?.label ?: "Thêm dấu", fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = BeVietnam,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(if (seg.mark != null) Mau.Vang else Mau.Vien).clickable(role = Role.Button) {
                                    MeetingStore.save(m.copy(segments = m.segments.toMutableList().also { it[i] = seg.copy(mark = ke) }))
                                }.padding(horizontal = 8.dp, vertical = 4.dp))
                            Spacer(Modifier.weight(1f))
                            Text("Đang sửa", style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedTextField(value = nhap, onValueChange = { nhap = it }, modifier = Modifier.fillMaxWidth(), textStyle = MaterialTheme.typography.bodyLarge, label = { Text("Sửa câu", fontFamily = BeVietnam) })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { playFrom(seg.start, seg.end + 0.3f) }, shape = RoundedCornerShape(10.dp)) { Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp)); Text("Nghe lại câu này", fontFamily = BeVietnam) }
                            Button(onClick = {
                                MeetingStore.save(m.copy(segments = m.segments.toMutableList().also { it[i] = seg.copy(text = nhap.trim()) })); sua = -1
                            }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) { Text("Lưu", fontFamily = BeVietnam) }
                        }
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (dangNghe) Mau.VangNhat else Color.Transparent)
                            .clickable { sua = i; nhap = seg.text; playFrom(seg.start, seg.end + 0.3f) }.padding(vertical = 12.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(Meeting.fmt(seg.start), fontSize = 13.sp, color = Mau.MucPhu, fontFamily = BeVietnam, modifier = Modifier.width(48.dp).padding(top = 2.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (seg.speaker.isNotEmpty()) Text(m.speakerName(seg.speaker), fontSize = 13.sp, fontWeight = FontWeight.Bold, fontFamily = BeVietnam, color = mauNguoi(nhan.indexOf(seg.speaker)))
                            seg.mark?.let { Text(it.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = BeVietnam, modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Mau.Vang).padding(horizontal = 8.dp, vertical = 2.dp)) }
                            Text(seg.text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    HorizontalDivider(color = Mau.Vien)
                }
            }
        }

        Row(Modifier.fillMaxWidth().background(Mau.Nen).padding(16.dp, 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { Jobs.transcribe(ctx, id) }, enabled = !job.running, modifier = Modifier.height(52.dp), shape = RoundedCornerShape(14.dp)) { Text("Chép lời kỹ", fontFamily = BeVietnam, fontWeight = FontWeight.SemiBold) }
            Button(
                onClick = { tab = 2; if (vn.banqlda.trolyhop.data.Minutes.load(id) == null) Jobs.geminiFromAudio(ctx, id) },
                enabled = (m.segments.isNotEmpty() || MeetingStore.audio(m).exists()) && !job.running, modifier = Modifier.weight(1f).height(52.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Mau.Vang, contentColor = Mau.Muc, disabledContainerColor = Mau.VangNhat, disabledContentColor = Mau.MucPhu),
            ) { Text("Soạn biên bản", fontFamily = BeVietnam, fontWeight = FontWeight.Bold) }
        }
    }

    if (hoiXoa) {
        val mb = MeetingStore.audioFiles(m).sumOf { it.length() } / 1_048_576.0
        val coFile = mb > 0.0
        AlertDialog(
            onDismissRequest = { hoiXoa = false },
            title = { Text("Xóa bản ghi này?", fontFamily = BeVietnam) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (coFile) "File ghi âm đang chiếm %.1f MB. Xóa rồi thì không nghe lại hay cho Gemini nghe lại được nữa, không khôi phục được.".format(mb) else "Cuộc họp này không còn file ghi âm.", fontFamily = BeVietnam)
                    if (coFile) Button(onClick = { playing = false; MeetingStore.deleteAudio(m); hoiXoa = false }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Mau.Do)) { Text("Chỉ xóa file ghi âm, giữ lời thoại và biên bản", fontFamily = BeVietnam) }
                    OutlinedButton(onClick = { hoiXoa = false; playing = false; onBack(); MeetingStore.delete(id) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                        Text("Xóa cả cuộc họp", fontFamily = BeVietnam, color = Mau.Do)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { hoiXoa = false }) { Text("Thôi", fontFamily = BeVietnam) } },
        )
    }

    doiTen?.let { l ->
        AlertDialog(
            onDismissRequest = { doiTen = null },
            title = { Text("Tên thật của $l", fontFamily = BeVietnam) },
            text = { OutlinedTextField(value = tenMoi, onValueChange = { tenMoi = it }, singleLine = true, label = { Text("Họ tên, chức vụ", fontFamily = BeVietnam) }) },
            confirmButton = { TextButton(onClick = { Jobs.renameSpeaker(id, l, tenMoi); doiTen = null }) { Text("Đổi tên", fontFamily = BeVietnam) } },
            dismissButton = { TextButton(onClick = { doiTen = null }) { Text("Thôi", fontFamily = BeVietnam) } },
        )
    }
}

private val MAU_NGUOI = listOf(Color(0xFF17324A), Color(0xFF2E7D5B), Color(0xFF8A4B08), Color(0xFF6A3D9A), Color(0xFFB3261E), Color(0xFF00677F), Color(0xFF5D4037), Color(0xFF455A64))
private fun mauNguoi(k: Int) = MAU_NGUOI[(k.coerceAtLeast(0)) % MAU_NGUOI.size]
