package vn.banqlda.trolyhop.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.banqlda.trolyhop.data.MarkKind
import vn.banqlda.trolyhop.data.Meeting
import vn.banqlda.trolyhop.record.RecordingService

@Composable
fun RecordScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val s by RecordingService.live.collectAsState()
    var dungLai by remember { mutableStateOf(false) }
    val nhay = rememberInfiniteTransition(label = "nhay").animateFloat(1f, 0.25f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "a")
    val list = rememberLazyListState()
    LaunchedEffect(s.segments.size, s.partial) { val n = s.segments.size + 1; if (n > 0) list.animateScrollToItem(n - 1) }
    var vuaDanh by remember { mutableStateOf<MarkKind?>(null) }
    LaunchedEffect(vuaDanh) { if (vuaDanh != null) { kotlinx.coroutines.delay(1500); vuaDanh = null } }

    Column(Modifier.fillMaxSize().background(Mau.ThepDem).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ChevronLeft, "Quay lại", tint = Color.White) }
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.clip(RoundedCornerShape(16.dp)).background(Mau.Do.copy(alpha = 0.22f)).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(10.dp).alpha(if (s.paused) 1f else nhay.value).clip(CircleShape).background(if (s.paused) Mau.Vang else Mau.DoSang))
                Text(if (s.paused) "Đang tạm dừng" else if (s.active) "Đang ghi, tắt màn hình vẫn ghi" else "Đang lưu", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFFFD9D5), fontFamily = BeVietnam)
            }
            Spacer(Modifier.weight(1f)); Spacer(Modifier.width(48.dp))
        }

        Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
            Text(s.title, style = MaterialTheme.typography.bodyMedium, color = Mau.ChuSang)
            Text(Meeting.fmt(s.seconds), style = MaterialTheme.typography.displayLarge, color = Color.White)
        }

        // Sóng âm: 60 nhịp gần nhất (mỗi nhịp 0,1 giây)
        Canvas(Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 16.dp)) {
            val n = 60; val gap = 3.dp.toPx(); val w = (size.width - gap * (n - 1)) / n
            val lv = s.levels
            for (i in 0 until n) {
                val v = lv.getOrNull(lv.size - n + i) ?: 0.03f
                val h = (v * size.height).coerceAtLeast(4.dp.toPx())
                drawRoundRect(if (i >= n - 8) Mau.Vang else Color(0xFF4F6E87), Offset(i * (w + gap), (size.height - h) / 2), Size(w, h), CornerRadius(2.dp.toPx()))
            }
        }

        s.error?.let { Text(it, color = Color(0xFFFFB4AB), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) }

        Column(
            Modifier.weight(1f).fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(24.dp)).background(Mau.ThepNhat).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row {
                Text("Lời thoại trực tiếp", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Mau.ChuSang, fontFamily = BeVietnam, modifier = Modifier.weight(1f))
                Text(if (s.lagSec > 3) "Đang chép theo, chậm ${s.lagSec.toInt()} giây" else "Chép trên máy", fontSize = 12.sp, color = Color(0xFF8FA6B8), fontFamily = BeVietnam)
            }
            LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
                itemsIndexed(s.segments) { i, seg ->
                    val cuoi = i == s.segments.lastIndex && s.partial.isBlank()
                    Text(
                        Meeting.fmt(seg.start) + "  " + seg.text,
                        fontSize = if (cuoi) 17.sp else 15.sp, lineHeight = if (cuoi) 25.sp else 22.sp, fontFamily = BeVietnam,
                        color = if (cuoi) Color.White else Color(0xFF9FB3C3),
                    )
                }
                item {
                    if (s.partial.isNotBlank()) Text(s.partial + " ▍", fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium, color = Color.White, fontFamily = BeVietnam)
                    else if (s.segments.isEmpty()) Text("Bắt đầu nói, chữ sẽ hiện ở đây.", fontSize = 15.sp, color = Color(0xFF8FA6B8), fontFamily = BeVietnam)
                }
            }
        }

        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MarkKind.entries.forEach { k ->
                val chinh = k == MarkKind.KET_LUAN
                val vua = vuaDanh == k
                Box(
                    Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp))
                        .then(if (chinh || vua) Modifier.background(if (vua) Color.White else Mau.Vang) else Modifier.border(1.dp, Mau.VienToi, RoundedCornerShape(14.dp)))
                        .clickable(role = Role.Button, enabled = s.active) { RecordingService.mark(k); vuaDanh = k },
                    contentAlignment = Alignment.Center,
                ) { Text(if (vua) "Đã đánh dấu" else k.label, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = if (chinh || vua) Mau.Muc else Color.White, fontFamily = BeVietnam) }
            }
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).border(1.dp, Mau.VienToi, CircleShape).clickable(role = Role.Button, enabled = s.active) { RecordingService.togglePause() },
                contentAlignment = Alignment.Center,
            ) { Icon(if (s.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, if (s.paused) "Ghi tiếp" else "Tạm dừng", tint = Color.White) }
            Box(
                Modifier.size(96.dp).clip(CircleShape).background(Mau.DoSang.copy(alpha = 0.25f)).padding(6.dp).clip(CircleShape).background(Color.White)
                    .clickable(role = Role.Button, onClickLabel = "Kết thúc", enabled = s.active) { dungLai = true },
                contentAlignment = Alignment.Center,
            ) { Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFFD93A2F))) }
            Spacer(Modifier.size(56.dp))
        }
    }

    if (dungLai) AlertDialog(
        onDismissRequest = { dungLai = false },
        title = { Text("Kết thúc cuộc họp?", fontFamily = BeVietnam) },
        text = { Text("Bản ghi ${Meeting.fmt(s.seconds)} sẽ được lưu. Chọn Kết thúc & tạo biên bản để Gemini nghe lại cả file, tách người nói và soạn biên bản. Bấm ra ngoài để ghi tiếp.", fontFamily = BeVietnam) },
        confirmButton = { TextButton(onClick = { dungLai = false; RecordingService.stop(ctx, taoBienBan = true) }) { Text("Kết thúc & tạo biên bản", fontFamily = BeVietnam, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { dungLai = false; RecordingService.stop(ctx) }) { Text("Chỉ lưu", fontFamily = BeVietnam) } },
    )
}
