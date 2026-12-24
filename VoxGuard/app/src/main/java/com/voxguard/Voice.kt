package com.voxguard
import android.annotation.SuppressLint
import android.content.Context
import android.media.*
import android.security.keystore.*
import com.k2fsa.sherpa.onnx.*
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import kotlin.math.sqrt

const val RATE = 16000

/** Records one utterance (energy-based speech detection). Audio stays in memory. */
@SuppressLint("MissingPermission")
fun record(active: () -> Boolean): FloatArray? {
  val rec = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, RATE * 2)
  val out = ArrayList<Float>(); val pre = ArrayDeque<FloatArray>()
  val buf = ShortArray(RATE / 10); var quiet = 0
  try {
    rec.startRecording()
    while (active() && out.size < RATE * 8) {
      val n = rec.read(buf, 0, buf.size); if (n <= 0) return null
      val f = FloatArray(n) { buf[it] / 32768f }
      val loud = sqrt(f.map { it * it }.average()) > 0.012
      if (out.isEmpty() && !loud) { pre.addLast(f); if (pre.size > 3) pre.removeFirst(); continue }
      if (out.isEmpty()) pre.forEach { p -> p.forEach(out::add) }
      f.forEach(out::add)
      quiet = if (loud) 0 else quiet + 1
      if (quiet >= 8) break
    }
  } finally { rec.release() }
  return if (active() && out.size > RATE) out.toFloatArray() else null
}

private fun unit(v: FloatArray): FloatArray { val m = sqrt(v.map { it * it }.sum()); return FloatArray(v.size) { v[it] / m } }

class Voice(private val ctx: Context) {
  private val speaker = SpeakerEmbeddingExtractor(ctx.assets, SpeakerEmbeddingExtractorConfig(model = "speaker.onnx"))
  private val asr = OfflineRecognizer(ctx.assets, OfflineRecognizerConfig(modelConfig = OfflineModelConfig(
    whisper = OfflineWhisperModelConfig(encoder = "encoder.onnx", decoder = "decoder.onnx"), tokens = "tokens.txt")))
  private val file = File(ctx.filesDir, "profile.bin")

  fun embed(a: FloatArray): FloatArray {
    val s = speaker.createStream()
    try { s.acceptWaveform(a, RATE); s.inputFinished(); return unit(speaker.compute(s)) } finally { s.release() }
  }

  fun text(a: FloatArray): String {
    val s = asr.createStream()
    try { s.acceptWaveform(a, RATE); asr.decode(s); return asr.getResult(s).text } finally { s.release() }
  }

  private fun key(): SecretKey {
    val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (ks.getKey("vox", null) as? SecretKey)?.let { return it }
    return KeyGenerator.getInstance("AES", "AndroidKeyStore").apply {
      init(KeyGenParameterSpec.Builder("vox", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
    }.generateKey()
  }

  fun save(samples: List<FloatArray>) {
    val mean = unit(FloatArray(samples[0].size) { i -> samples.map { it[i] }.sum() })
    val b = ByteBuffer.allocate(mean.size * 4); mean.forEach { b.putFloat(it) }
    val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
    file.writeBytes(c.iv + c.doFinal(b.array()))
  }

  fun enrolled() = file.exists()
  fun delete() { file.delete() }

  /** Cosine similarity with the owner; -1 if not enrolled. */
  fun score(a: FloatArray): Float {
    if (!enrolled()) return -1f
    val d = file.readBytes()
    val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, d, 0, 12)) }
    val p = ByteBuffer.wrap(c.doFinal(d, 12, d.size - 12)).asFloatBuffer()
    val e = embed(a)
    return e.indices.map { e[it] * p.get(it) }.sum()
  }
}
