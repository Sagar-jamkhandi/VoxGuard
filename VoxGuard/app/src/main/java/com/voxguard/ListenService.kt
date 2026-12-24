package com.voxguard
import android.app.*
import android.app.admin.*
import android.content.*
import android.hardware.camera2.*
import android.os.*
import android.speech.tts.TextToSpeech
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow

class Admin : DeviceAdminReceiver()

class ListenService : Service() {
  companion object {
    val on = MutableStateFlow(false)
    val log = MutableStateFlow(listOf<String>())
    fun add(s: String) { log.value = (listOf("${LocalTime.now().withNano(0)}  $s") + log.value).take(50) }
  }
  @Volatile private var run = false
  private var tts: TextToSpeech? = null
  override fun onBind(i: Intent?) = null

  override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
    if (i?.action == "stop") { stopSelf(); return START_NOT_STICKY }
    if (run) return START_NOT_STICKY
    getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("m", "Listening", NotificationManager.IMPORTANCE_LOW))
    val stop = PendingIntent.getService(this, 0, Intent(this, ListenService::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE)
    startForeground(1, Notification.Builder(this, "m").setSmallIcon(android.R.drawable.ic_btn_speak_now)
      .setContentTitle("VoxGuard is using the microphone")
      .addAction(Notification.Action.Builder(null, "Stop", stop).build()).build())
    run = true; on.value = true
    tts = TextToSpeech(this) {}
    Thread { loop() }.start()
    return START_NOT_STICKY
  }

  private fun loop() {
    try {
      val v = Voice(this); var fails = 0
      while (run) {
        val a = record { run } ?: continue
        val cmd = parse(v.text(a)) ?: continue  // ignore speech without the wake phrase
        val score = v.score(a)                   // same audio for identity and command
        val limit = getSharedPreferences("s", 0).getFloat("t", 0.6f)
        if (score < limit) {
          add("Rejected voice (%.2f)".format(score))
          if (++fails >= 5) { add("Locked out for 60 s"); Thread.sleep(60_000); fails = 0 }
          continue
        }
        fails = 0; add("Accepted (%.2f): %s".format(score, cmd.toString().substringBefore('@')))
        if (run) act(cmd)
      }
    } catch (e: Exception) { add("Error: ${e.message}"); stopSelf() }
  }

  private fun say(s: String) { add(s); tts?.speak(s, TextToSpeech.QUEUE_FLUSH, null, "v") }

  private fun act(c: Cmd) {
    when (c) {
      is Cmd.Open -> {
        val apps = packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
          .map { it.loadLabel(packageManager).toString() to it.activityInfo.packageName }.distinctBy { it.second }
        val m = matchApps(c.app, apps)
        when {
          m.isEmpty() -> say("I can't find an app called ${c.app}")
          m.size > 1 -> say("Which one: " + m.take(4).joinToString { it.first })
          getSystemService(KeyguardManager::class.java).isKeyguardLocked -> say("Unlock your phone first")
          !android.provider.Settings.canDrawOverlays(this) -> say("Allow display over other apps first")
          else -> { say("Opening ${m[0].first}"); startActivity(packageManager.getLaunchIntentForPackage(m[0].second)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
      }
      Cmd.Lock -> {
        val d = getSystemService(DevicePolicyManager::class.java)
        if (d.isAdminActive(ComponentName(this, Admin::class.java))) d.lockNow() else say("Enable device admin first")
      }
      Cmd.Time -> say(LocalTime.now().format(DateTimeFormatter.ofPattern("h:mm a")))
      Cmd.Battery -> say("Battery ${getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)} percent")
      Cmd.Torch -> {
        val cm = getSystemService(CameraManager::class.java)
        val cam = cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        if (cam == null) say("No flashlight found") else cm.setTorchMode(cam, true)
      }
      Cmd.Stop -> stopSelf()
      Cmd.Unknown -> say("I don't know that command")
    }
  }

  override fun onDestroy() { run = false; on.value = false; tts?.shutdown() }
}
