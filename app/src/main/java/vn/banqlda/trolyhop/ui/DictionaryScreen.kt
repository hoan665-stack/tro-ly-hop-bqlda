package vn.banqlda.trolyhop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import vn.banqlda.trolyhop.data.MeetingStore

@Composable
fun DictionaryScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(MeetingStore.dictionary(ctx)) }
    var daLuu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Mau.Nen).statusBarsPadding().navigationBarsPadding().imePadding().padding(bottom = 12.dp)) {
        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ChevronLeft, "Quay lại") }
            Text("Từ điển chuyên ngành", style = MaterialTheme.typography.titleMedium)
        }
        Text("Mỗi dòng một cụm từ: tên dự án, tên người, thuật ngữ. App ưu tiên nhận đúng các cụm này khi chép lời.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 20.dp))
        OutlinedTextField(value = text, onValueChange = { text = it; daLuu = false }, modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp), textStyle = MaterialTheme.typography.bodyLarge)
        Button(onClick = { MeetingStore.saveDictionary(ctx, text); daLuu = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(52.dp), shape = RoundedCornerShape(14.dp)) {
            Text(if (daLuu) "Đã lưu" else "Lưu từ điển", fontFamily = BeVietnam)
        }
    }
}
