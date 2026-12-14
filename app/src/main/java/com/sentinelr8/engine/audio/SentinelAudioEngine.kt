package com.sentinelr8.engine.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.AudioMode
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.ThreatCategory
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

class SentinelAudioEngine(
    context: Context
) {
    private val appContext = context.applicationContext
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val toneExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "SentinelAudioTone").apply { isDaemon = true }
    }

    private val voiceCooldownMap = ConcurrentHashMap<String, Long>()
    @Volatile
    private var lastGlobalVoiceMs = 0L
    @Volatile
    private var lastGeigerPulseMs = 0L
    @Volatile
    private var ttsReady = false
    @Volatile
    private var released = false

    private val audioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val toneAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private val focusRequest: AudioFocusRequest =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(audioAttributes)
            .setAcceptsDelayedFocusGain(false)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener { }
            .build()

    private var tts: TextToSpeech? = null

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS && !released) {
                    val result = tts?.setLanguage(Locale.US)
                    tts?.setSpeechRate(1.12f)
                    tts?.setAudioAttributes(audioAttributes)
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) {
                            abandonAudioFocus()
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            abandonAudioFocus()
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            abandonAudioFocus()
                        }
                    })
                    ttsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                        result != TextToSpeech.LANG_NOT_SUPPORTED
                } else {
                    ttsReady = false
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "TextToSpeech initialization failed", t)
            ttsReady = false
        }
    }

    fun onTopThreatUpdate(
        threat: DetectedThreat?,
        settings: SentinelSettings,
        quietRideActive: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (released || threat == null) return
        if (settings.masterMuted) return
        if (settings.audioMode == AudioMode.VISUAL_ONLY) return
        if (threat.isLockedOut || threat.isMuted) return

        // Quiet Ride suppresses audio for LOW and MEDIUM threats
        if (quietRideActive && threat.confidence != ConfidenceLevel.HIGH) {
            return
        }

        val lastVoiceForThreat = voiceCooldownMap[threat.id] ?: 0L
        val canSpeak = settings.audioMode == AudioMode.VOICE_AND_TONES &&
            ttsReady &&
            (nowMs - lastVoiceForThreat >= VOICE_COOLDOWN_PER_THREAT_MS) &&
            (nowMs - lastGlobalVoiceMs >= GLOBAL_VOICE_SPACING_MS)

        if (canSpeak) {
            voiceCooldownMap[threat.id] = nowMs
            lastGlobalVoiceMs = nowMs
            lastGeigerPulseMs = nowMs
            val phrase = buildSpokenCallout(threat)
            playToneAndSpeak(threat.category, phrase)
            return
        }

        // Geiger ramp-up pulse interval driven by signalBars (1..8)
        val geigerIntervalMs = geigerIntervalForBars(threat.signalBars)
        if (nowMs - lastGeigerPulseMs >= geigerIntervalMs) {
            lastGeigerPulseMs = nowMs
            playCategoryToneAsync(threat.category, shortPulse = true)
        }
    }

    fun shutdown() {
        released = true
        ttsReady = false
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (t: Throwable) {
            Log.w(TAG, "Error shutting down TTS", t)
        }
        tts = null
        abandonAudioFocus()
        toneExecutor.shutdownNow()
    }

    private fun playToneAndSpeak(category: ThreatCategory, phrase: String) {
        if (released) return
        toneExecutor.execute {
            if (released) return@execute
            requestAudioFocus()
            playCategoryToneSync(category, shortPulse = false)
            if (!released && ttsReady) {
                val utteranceId = UUID.randomUUID().toString()
                val params = Bundle().apply {
                    putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
                }
                val queued = tts?.speak(phrase, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
                if (queued != TextToSpeech.SUCCESS) {
                    abandonAudioFocus()
                }
            } else {
                abandonAudioFocus()
            }
        }
    }

    private fun playCategoryToneAsync(category: ThreatCategory, shortPulse: Boolean) {
        if (released) return
        toneExecutor.execute {
            if (released) return@execute
            requestAudioFocus()
            try {
                playCategoryToneSync(category, shortPulse)
            } finally {
                abandonAudioFocus()
            }
        }
    }

    private fun playCategoryToneSync(category: ThreatCategory, shortPulse: Boolean) {
        // Distinct non-R8 tonal signatures so Sentinel R8 never confuses with Ka-band radar alerts
        val notes: List<Pair<Double, Int>> = when (category) {
            ThreatCategory.MOBILE_PATROL_BLE -> if (shortPulse) {
                listOf(880.0 to 55)
            } else {
                listOf(587.33 to 80, 0.0 to 35, 880.0 to 100)
            }
            ThreatCategory.MOBILE_PATROL_ROUTER -> if (shortPulse) {
                listOf(659.25 to 55)
            } else {
                listOf(523.25 to 75, 0.0 to 35, 659.25 to 90)
            }
            ThreatCategory.FIXED_ALPR -> if (shortPulse) {
                listOf(440.0 to 50)
            } else {
                listOf(440.0 to 110)
            }
            ThreatCategory.CROWD_POLICE -> if (shortPulse) {
                listOf(783.99 to 50)
            } else {
                listOf(698.46 to 65, 0.0 to 25, 523.25 to 65, 0.0 to 25, 783.99 to 85)
            }
            ThreatCategory.CUSTOM -> if (shortPulse) {
                listOf(622.25 to 50)
            } else {
                listOf(622.25 to 90)
            }
        }

        val pcm = synthesizeSequence(notes)
        if (pcm.isEmpty()) return

        var track: AudioTrack? = null
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val bufferBytes = maxOf(minBuf, pcm.size * 2)
            track = AudioTrack.Builder()
                .setAudioAttributes(toneAttributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            val totalDurationMs = notes.sumOf { it.second }.toLong()
            Thread.sleep(totalDurationMs + 25L)
            track.stop()
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (t: Throwable) {
            Log.w(TAG, "Error playing synthesized alert tone", t)
        } finally {
            try {
                track?.release()
            } catch (_: Throwable) {
            }
        }
    }

    private fun synthesizeSequence(notes: List<Pair<Double, Int>>): ShortArray {
        val totalSamples = notes.sumOf { (SAMPLE_RATE * it.second) / 1000 }
        if (totalSamples <= 0) return ShortArray(0)
        val out = ShortArray(totalSamples)
        var offset = 0

        for ((freqHz, durationMs) in notes) {
            val count = (SAMPLE_RATE * durationMs) / 1000
            if (freqHz <= 0.0) {
                offset += count
                continue
            }
            val fadeSamples = min(count / 5, (SAMPLE_RATE * 8) / 1000).coerceAtLeast(1)
            for (i in 0 until count) {
                val env = when {
                    i < fadeSamples -> i.toDouble() / fadeSamples
                    i > count - fadeSamples -> (count - i).toDouble() / fadeSamples
                    else -> 1.0
                }
                val angle = 2.0 * PI * freqHz * i / SAMPLE_RATE
                val sample = sin(angle) * env * TONE_AMPLITUDE * Short.MAX_VALUE
                if (offset + i < out.size) {
                    out[offset + i] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
            }
            offset += count
        }
        return out
    }

    private fun buildSpokenCallout(threat: DetectedThreat): String {
        val strengthWord = when {
            threat.signalBars >= 6 -> "strong"
            threat.trend == ApproachTrend.APPROACHING -> "approaching"
            else -> "nearby"
        }

        return when (threat.category) {
            ThreatCategory.MOBILE_PATROL_BLE -> {
                val name = if (threat.displayName.contains("Axon", ignoreCase = true)) {
                    "Axon signal"
                } else {
                    threat.displayName
                }
                "$name, $strengthWord"
            }
            ThreatCategory.MOBILE_PATROL_ROUTER -> {
                val label = if (threat.displayName.contains("Fleet", ignoreCase = true)) {
                    "Fleet router"
                } else {
                    "Patrol router"
                }
                "$label, $strengthWord"
            }
            ThreatCategory.FIXED_ALPR -> {
                if (threat.displayName.contains("Flock", ignoreCase = true)) {
                    "Flock camera nearby"
                } else {
                    "ALPR camera nearby"
                }
            }
            ThreatCategory.CROWD_POLICE -> {
                val distMiles = (threat.distanceMeters ?: 0.0) / 1609.344
                val prefix = when (threat.subtype?.uppercase(Locale.US)) {
                    "POLICE_HIDING" -> "Police hiding"
                    "POLICE_WITH_MOBILE_CAMERA" -> "Mobile speed camera"
                    else -> "Police reported"
                }
                if (distMiles >= 0.1) {
                    String.format(Locale.US, "%s %.1f miles ahead", prefix, distMiles)
                } else {
                    "$prefix ahead"
                }
            }
            ThreatCategory.CUSTOM -> "${threat.displayName}, $strengthWord"
        }
    }

    private fun requestAudioFocus() {
        try {
            audioManager?.requestAudioFocus(focusRequest)
        } catch (t: Throwable) {
            Log.w(TAG, "Error requesting audio focus", t)
        }
    }

    private fun abandonAudioFocus() {
        try {
            audioManager?.abandonAudioFocusRequest(focusRequest)
        } catch (t: Throwable) {
            Log.w(TAG, "Error abandoning audio focus", t)
        }
    }

    companion object {
        private const val TAG = "SentinelAudioEngine"
        private const val SAMPLE_RATE = 44_100
        private const val TONE_AMPLITUDE = 0.42
        private const val VOICE_COOLDOWN_PER_THREAT_MS = 10_000L
        private const val GLOBAL_VOICE_SPACING_MS = 3_500L

        fun geigerIntervalForBars(signalBars: Int): Long = when (signalBars.coerceIn(1, 8)) {
            8 -> 450L
            7 -> 650L
            6 -> 900L
            5 -> 1_200L
            4 -> 1_600L
            3 -> 2_100L
            2 -> 2_800L
            else -> 3_500L
        }
    }
}
