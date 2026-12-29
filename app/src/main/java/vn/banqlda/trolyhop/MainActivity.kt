package vn.banqlda.trolyhop

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import vn.banqlda.trolyhop.record.RecordingService
import vn.banqlda.trolyhop.ui.DictionaryScreen
import vn.banqlda.trolyhop.ui.HomeScreen
import vn.banqlda.trolyhop.ui.RecordScreen
import vn.banqlda.trolyhop.ui.SettingsScreen
import vn.banqlda.trolyhop.ui.TranscriptScreen
import vn.banqlda.trolyhop.ui.TroLyHopTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        vn.banqlda.trolyhop.update.Updater.check(this)
        setContent {
            TroLyHopTheme {
                // "home", "record", "dict", "meeting:<id>"
                var route by rememberSaveable { mutableStateOf(if (RecordingService.live.value.active) "record" else "home") }
                val live by RecordingService.live.collectAsState()
                LaunchedEffect(live.finishedId) {
                    live.finishedId?.let { route = "meeting:$it"; RecordingService.consumeFinished() }
                }
                BackHandler(enabled = route != "home") { route = "home" }
                when {
                    route == "record" -> RecordScreen(onBack = { route = "home" })
                    route == "dict" -> DictionaryScreen(onBack = { route = "home" })
                    route == "settings" -> SettingsScreen(onBack = { route = "home" })
                    route.startsWith("meeting:") -> TranscriptScreen(route.removePrefix("meeting:"), onBack = { route = "home" }, onSettings = { route = "settings" })
                    else -> HomeScreen(
                        onRecord = { route = "record" },
                        onOpen = { route = "meeting:$it" },
                        onDictionary = { route = "dict" },
                        onSettings = { route = "settings" },
                    )
                }
            }
        }
    }
}
