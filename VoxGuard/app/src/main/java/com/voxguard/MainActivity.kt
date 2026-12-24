package com.voxguard
import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.concurrent.thread

private val prompts = listOf("Hey Vox, open YouTube", "Hey Vox, what time is it", "The quick brown fox jumps over the lazy dog, said slowly",
  "Say this one quickly: my voice belongs to me", "Say this in a higher pitch: today is a good day")

class MainActivity : ComponentActivity() {
  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO, "android.permission.POST_NOTIFICATIONS"), 1)
    val voice by lazy { Voice(applicationContext) }
    setContent {
      MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF7CE0C3), background = Color(0xFF0D1424), surface = Color(0xFF0D1424))) {
        Surface(Modifier.fillMaxSize()) {
          val on by ListenService.on.collectAsState()
          val log by ListenService.log.collectAsState()
          val samples = remember { mutableStateListOf<FloatArray>() }
          var busy by remember { mutableStateOf(false) }
          var msg by remember { mutableStateOf("") }
          var t by remember { mutableFloatStateOf(getSharedPreferences("s", 0).getFloat("t", 0.6f)) }
          fun mic(work: (FloatArray) -> Unit) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { msg = "Allow the microphone in system settings"; return }
            busy = true; msg = "Listening…"
            val end = System.currentTimeMillis() + 10_000
            thread {
              try { val a = record { System.currentTimeMillis() < end }; if (a == null) msg = "Didn’t hear enough, try again" else work(a) }
              catch (e: Exception) { msg = "Error: ${e.message}" }
              busy = false
            }
          }
          LazyColumn(Modifier.safeDrawingPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text("VoxGuard AI", style = MaterialTheme.typography.headlineLarge); Text(if (on) "Listening" else "Microphone off") }
            item {
              Button({ startForegroundService(Intent(this@MainActivity, ListenService::class.java).apply { if (on) action = "stop" }) },
                enabled = on || !busy, modifier = Modifier.fillMaxWidth().height(72.dp)) { Text(if (on) "Stop listening" else "Start listening") }
            }
            item {
              Text(msg)
              OutlinedButton({ mic { a ->
                samples.add(voice.embed(a)); msg = "Saved sample ${samples.size}"
                if (samples.size == prompts.size) { voice.save(samples.toList()); samples.clear(); msg = "Voice registered" }
              } }, enabled = !busy && !on) { Text("Record: “${prompts[samples.size % prompts.size]}”") }
              OutlinedButton({ mic { a -> msg = "Similarity %.2f (needs %.2f)".format(voice.score(a), t) } }, enabled = !busy && !on) { Text("Test a voice") }
              Text("Strictness %.2f".format(t))
              Slider(t, { t = it; getSharedPreferences("s", 0).edit().putFloat("t", it).apply() }, valueRange = 0.4f..0.85f)
              TextButton({ startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(this@MainActivity, Admin::class.java))
                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Lets VoxGuard lock the screen. It cannot unlock it.")) }) { Text("Allow screen locking") }
              TextButton({ startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }) { Text("Allow opening apps from the background") }
              TextButton({ voice.delete(); samples.clear(); msg = "Voice profile deleted" }, enabled = !on) { Text("Delete voice profile") }
              Text("Recent activity", style = MaterialTheme.typography.titleMedium)
            }
            items(log) { Text(it) }
          }
        }
      }
    }
  }
}
