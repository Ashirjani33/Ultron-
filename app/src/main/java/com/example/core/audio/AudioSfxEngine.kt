package com.example.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

private const val TAG = "AudioSfxEngine"
private const val SAMPLE_RATE = 22050

enum class UltronSfx(val label: String) {
    ACKNOWLEDGE("Acknowledge"),
    REPULSOR("Repulsor"),
    SONAR("Sonar Ping"),
    SERVO("Servo Whir"),
    ALARM("Red Alert"),
    BASS_DROP("Bass Drop"),
    GLITCH("Glitch")
}

class AudioSfxEngine(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _ttsReady = MutableStateFlow(false)
    val ttsReady: StateFlow<Boolean> = _ttsReady.asStateFlow()

    private var tts: TextToSpeech? = null

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale.US
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            _isSpeaking.value = false
                        }
                    })
                    _ttsReady.value = true
                } else {
                    Log.w(TAG, "TextToSpeech init failed with status $status")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "TextToSpeech unavailable: ${e.message}")
        }
    }

    fun speak(text: String, pitch: Float, rate: Float, enabled: Boolean) {
        if (!enabled || !_ttsReady.value || text.isBlank()) return
        val clean = text
            .replace(Regex("[*#`_]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(1200)
        if (clean.isEmpty()) return
        try {
            tts?.setPitch(pitch.coerceIn(0.5f, 1.4f))
            tts?.setSpeechRate(rate.coerceIn(0.6f, 1.6f))
            tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "ultron_utt_${System.currentTimeMillis()}")
        } catch (e: Exception) {
            Log.w(TAG, "TTS speak error: ${e.message}")
            _isSpeaking.value = false
        }
    }

    fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        } finally {
            _isSpeaking.value = false
        }
    }

    fun playSfx(sfx: UltronSfx, enabled: Boolean = true) {
        if (!enabled) return
        scope.launch {
            val samples = when (sfx) {
                UltronSfx.ACKNOWLEDGE -> synthesizeAcknowledge()
                UltronSfx.REPULSOR -> synthesizeRepulsor()
                UltronSfx.SONAR -> synthesizeSonar()
                UltronSfx.SERVO -> synthesizeServo()
                UltronSfx.ALARM -> synthesizeAlarm()
                UltronSfx.BASS_DROP -> synthesizeBassDrop()
                UltronSfx.GLITCH -> synthesizeGlitch()
            }
            playPcm(samples)
        }
    }

    fun playByName(name: String, enabled: Boolean = true) {
        val target = when (name.lowercase()) {
            "repulsor" -> UltronSfx.REPULSOR
            "sonar" -> UltronSfx.SONAR
            "servo" -> UltronSfx.SERVO
            "alarm" -> UltronSfx.ALARM
            "bass_drop" -> UltronSfx.BASS_DROP
            "glitch" -> UltronSfx.GLITCH
            else -> UltronSfx.ACKNOWLEDGE
        }
        playSfx(target, enabled)
    }

    fun playBootSequence(enabled: Boolean = true) {
        if (!enabled) return
        scope.launch {
            val repulsor = synthesizeRepulsor()
            val gap = ShortArray((SAMPLE_RATE * 0.06).toInt())
            val drop = synthesizeBassDrop()
            playPcm(repulsor + gap + drop)
        }
    }

    private fun synthesizeAcknowledge(): ShortArray {
        val n = (SAMPLE_RATE * 0.18).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val freq = if (t < 0.08) 620.0 else 940.0
            val env = exp(-t * 12.0)
            (sin(2.0 * PI * freq * t) * env * 0.38 * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun synthesizeRepulsor(): ShortArray {
        val n = (SAMPLE_RATE * 0.55).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val freq = 220.0 + (t / 0.55) * 1450.0
            val env = if (t < 0.42) (t / 0.42) else exp(-(t - 0.42) * 28.0)
            val tone = sin(2.0 * PI * freq * t) + 0.35 * sin(2.0 * PI * freq * 1.5 * t)
            (tone * env * 0.32 * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun synthesizeSonar(): ShortArray {
        val n = (SAMPLE_RATE * 0.65).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 5.2)
            val tone = sin(2.0 * PI * 1120.0 * t)
            (tone * env * 0.42 * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun synthesizeServo(): ShortArray {
        val n = (SAMPLE_RATE * 0.35).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val freq = 140.0 + 95.0 * sin(2.0 * PI * 9.0 * t)
            val env = sin(PI * (t / 0.35))
            (sin(2.0 * PI * freq * t) * env * 0.35 * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun synthesizeAlarm(): ShortArray {
        val n = (SAMPLE_RATE * 0.6).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val pulse = if ((t * 4.0).toInt() % 2 == 0) 1.0 else 0.25
            val freq = if ((t * 8.0).toInt() % 2 == 0) 740.0 else 520.0
            (sin(2.0 * PI * freq * t) * pulse * 0.4 * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun synthesizeBassDrop(): ShortArray {
        val n = (SAMPLE_RATE * 0.7).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val freq = 150.0 * exp(-t * 2.2) + 36.0
            val env = exp(-t * 2.6)
            (sin(2.0 * PI * freq * t) * env * 0.55 * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private fun synthesizeGlitch(): ShortArray {
        val n = (SAMPLE_RATE * 0.28).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val gate = if (i % 450 < 240) 1.0 else 0.15
            val noise = (Random.nextDouble() * 2.0 - 1.0) * 0.4 + sin(2.0 * PI * 1850.0 * t) * 0.35
            (noise * gate * exp(-t * 4.0) * 0.35 * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun playPcm(samples: ShortArray) {
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val byteSize = maxOf(minBuf, samples.size * 2)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(byteSize)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(samples, 0, samples.size)
            track.play()
            Thread.sleep((samples.size * 1000L / SAMPLE_RATE) + 40L)
            track.stop()
            track.release()
        } catch (e: Exception) {
            Log.w(TAG, "SFX playback error: ${e.message}")
        }
    }

    fun shutdown() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
    }
}
