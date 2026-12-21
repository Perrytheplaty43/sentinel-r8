package com.sentinelr8.engine.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.AudioMode
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.DirectionSource
import com.sentinelr8.domain.model.DistanceEstimate
import com.sentinelr8.domain.model.RelativeDirection
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Alert audio.
 *
 *  - Tones play through one streaming [AudioTrack] "session" that stays open (writing silence
 *    between beeps) while alerts are active. That keeps a car Bluetooth (A2DP) stream awake so
 *    short beeps are not swallowed, gives sample-accurate Geiger timing, and holds a single
 *    transient-duck focus request instead of ducking music up and down every second.
 *  - Focus is reference counted (session + speech) and only abandoned by the last holder.
 *  - Beeps are suppressed while TTS is speaking; nothing plays during calls or when focus is denied.
 */
class SentinelAudioEngine(
    context: Context
) {
    private val appContext = context.applicationContext
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private val policy = AlertPolicy()
    private val lock = Any()

    @Volatile private var latest: DetectedThreat? = null
    @Volatile private var released = false
    @Volatile private var ttsReady = false
    @Volatile private var speaking = false
    @Volatile private var speakingSinceMs = 0L
    @Volatile private var lastGlobalVoiceMs = 0L
    @Volatile private var nextBeepAtMs = 0L
    @Volatile private var viaCarAudio = true
    @Volatile private var alertVolume = 0.85f
    /** Bumped whenever speech is stopped, so a callout scheduled before the stop is not spoken. */
    @Volatile private var speechEpoch = 0

    private val focusHolders = AtomicInteger(0)
    private var activeFocusRequest: AudioFocusRequest? = null
    private var session: ToneSession? = null
    private var tts: TextToSpeech? = null

    /** One focus reference for all scheduled / playing callouts, however many overlap. */
    private val speechGate = SpeechFocusGate(acquireFocus = { acquireFocus() }, releaseFocus = { releaseFocus() })

    private val pcmCache = HashMap<Pair<ThreatCategory, Boolean>, ShortArray>()

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                Log.i(TAG, "Audio focus lost ($change); silencing alerts")
                endSession()
                stopSpeech()
            }
        }
    }

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS && !released) {
                    val result = tts?.setLanguage(Locale.US)
                    tts?.setSpeechRate(1.12f)
                    tts?.setAudioAttributes(attributesFor(viaCarAudio, speech = true))
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) = onUtteranceFinished(utteranceId)

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) = onUtteranceFinished(utteranceId)

                        override fun onError(utteranceId: String?, errorCode: Int) = onUtteranceFinished(utteranceId)

                        override fun onStop(utteranceId: String?, interrupted: Boolean) =
                            onUtteranceFinished(utteranceId)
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

    /**
     * Called on the 1 s tick and when a new threat appears, from different coroutines: serialized
     * so two callers can't both decide to announce the same threat.
     */
    @Synchronized
    fun onTopThreatUpdate(
        threat: DetectedThreat?,
        settings: SentinelSettings,
        quietRideActive: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (released) return
        applyRouting(settings.alertsViaCarAudio)
        applyVolume(settings.alertVolume)

        if (threat == null || !isAudible(threat, settings, quietRideActive)) {
            latest = null
            if (isInCall()) {
                endSession()
                stopSpeech()
            } else if (settings.masterMuted && speaking) {
                // Master Mute silences the sentence being spoken, not only the next one.
                stopSpeech()
            }
            return
        }
        latest = threat
        if (speaking && SystemClock.elapsedRealtime() - speakingSinceMs > MAX_SPEECH_MS) {
            // The speech engine never reported back: stop waiting for it.
            speechGate.endAll()
            markSpeechIdle()
        }

        if (policy.shouldAnnounce(threat, nowMs) && nowMs - lastGlobalVoiceMs >= GLOBAL_VOICE_SPACING_MS) {
            if (!ensureSession()) return
            policy.markAnnounced(threat, nowMs)
            lastGlobalVoiceMs = nowMs
            nextBeepAtMs = nowMs + geigerIntervalForBars(threat.signalBars)
            // A faint, steady router-only hit gets a soft chirp; it is voiced once it is stronger
            // (+2 bars re-announces) or approaching.
            val voice = AlertPolicy.voiceAllowed(threat)
            val chime = pcmFor(threat.category, shortPulse = !voice)
            session?.enqueue(chime)
            if (voice && settings.audioMode == AudioMode.VOICE_AND_TONES && ttsReady) {
                val phrase = buildSpokenCallout(threat)
                val chimeMs = chime.size * 1000L / SAMPLE_RATE
                val flush = AlertPolicy.isPriorityCallout(threat)
                scheduleSpeech(phrase, flush, chimeMs + 60L, threatId = threat.id)
            }
            return
        }

        if (policy.beepsAllowed(threat, nowMs) && nowMs >= nextBeepAtMs - BEEP_LOOKAHEAD_MS) {
            ensureSession()
        }
    }

    /**
     * Called on the 1 s tick with every active threat id: plays one "<name> signal lost" cue for an
     * announced RF patrol track that has just dropped out, so a pass never ends in silence.
     */
    @Synchronized
    fun onActiveThreatIds(
        activeIds: Set<String>,
        settings: SentinelSettings,
        quietRideActive: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (released) return
        val lost = policy.takeLost(activeIds, nowMs)
            .firstOrNull { isAudible(it, settings, quietRideActive) } ?: return
        if (speaking || nowMs - lastGlobalVoiceMs < GLOBAL_VOICE_SPACING_MS) return
        if (!ensureSession()) return
        lastGlobalVoiceMs = nowMs
        val pulse = pcmFor(lost.category, shortPulse = true)
        session?.enqueue(pulse)
        if (settings.audioMode == AudioMode.VOICE_AND_TONES && ttsReady) {
            val phrase = buildLostCallout(lost)
            val pulseMs = pulse.size * 1000L / SAMPLE_RATE
            scheduleSpeech(phrase, flush = false, delayMs = pulseMs + 60L)
        }
    }

    /**
     * The driver dismissed [threatId] (mute, lockout, "not police"): end its encounter so it is
     * not announced as "signal lost" a few seconds later.
     */
    fun forgetThreat(threatId: String) {
        policy.forget(threatId)
    }

    @Synchronized
    fun shutdown() {
        released = true
        ttsReady = false
        latest = null
        mainHandler.removeCallbacksAndMessages(null)
        endSession()
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (t: Throwable) {
            Log.w(TAG, "Error shutting down TTS", t)
        }
        tts = null
        speechEpoch++
        speechGate.endAll()
        speaking = false
        while (focusHolders.get() > 0) releaseFocus()
        policy.clear()
    }

    // ---------------------------------------------------------------- gating

    private fun isAudible(threat: DetectedThreat, settings: SentinelSettings, quietRideActive: Boolean): Boolean {
        if (settings.masterMuted || settings.audioMode == AudioMode.VISUAL_ONLY) return false
        if (settings.alertVolume <= 0.01f) return false
        if (threat.isLockedOut || threat.isMuted || threat.hudOnly || AlertPolicy.isRouteSuppressed(threat)) return false
        // The physical Uniden R8 in the car is already alerting; never double-beep or echo it on the phone.
        if (threat.source == SignalSource.UNIDEN_R8) return false
        if (quietRideActive && threat.confidence != ConfidenceLevel.HIGH) return false
        // Crowd reports behind the car are shown on the HUD only.
        if (threat.category == ThreatCategory.CROWD_POLICE && threat.trend == ApproachTrend.RECEDING) return false
        if (isInCall()) return false
        return true
    }

    private fun isInCall(): Boolean {
        val mode = audioManager?.mode ?: return false
        return mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE
    }

    private fun applyRouting(carAudio: Boolean) {
        if (carAudio == viaCarAudio) return
        viaCarAudio = carAudio
        endSession()
        try {
            tts?.setAudioAttributes(attributesFor(carAudio, speech = true))
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to update TTS audio attributes", t)
        }
    }

    private fun applyVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        if (clamped == alertVolume) return
        alertVolume = clamped
        synchronized(lock) {
            session?.setVolume(clamped)
        }
    }

    // ---------------------------------------------------------------- speech

    /**
     * [flush] interrupts whatever is being said (priority escalations only); otherwise the phrase
     * is queued, so a callout is never cut off mid-sentence by a less important one.
     */
    private fun scheduleSpeech(phrase: String, flush: Boolean, delayMs: Long, threatId: String? = null) {
        speaking = true
        speakingSinceMs = SystemClock.elapsedRealtime()
        speechGate.reserve()
        val epoch = speechEpoch
        mainHandler.postDelayed({ speak(phrase, flush, epoch, threatId) }, delayMs)
    }

    private fun speak(phrase: String, flush: Boolean, epoch: Int, threatId: String? = null) {
        if (released || !ttsReady || epoch != speechEpoch) {
            if (speechGate.abandonReservation()) markSpeechIdle()
            return
        }
        if (threatId != null) {
            val cur = latest
            if (cur == null || cur.id != threatId || AlertPolicy.isRouteSuppressed(cur)) {
                if (speechGate.abandonReservation()) markSpeechIdle()
                return
            }
        }
        val utteranceId = UUID.randomUUID().toString()
        speechGate.begin(utteranceId, flush)
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, alertVolume.coerceIn(0f, 1f))
        }
        val result = try {
            val mode = if (flush) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            tts?.speak(phrase, mode, params, utteranceId)
        } catch (t: Throwable) {
            Log.w(TAG, "TTS speak failed", t)
            TextToSpeech.ERROR
        }
        if (result != TextToSpeech.SUCCESS) onUtteranceFinished(utteranceId)
    }

    /** Speech-engine callback (binder thread): beeps resume once the last queued callout is done. */
    private fun onUtteranceFinished(utteranceId: String?) {
        if (speechGate.end(utteranceId ?: "")) markSpeechIdle()
    }

    private fun markSpeechIdle() {
        if (speaking) {
            speaking = false
            // Give the next Geiger pulse a little breathing room after the utterance.
            nextBeepAtMs = System.currentTimeMillis() + 600L
        }
    }

    private fun stopSpeech() {
        speechEpoch++
        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
        speechGate.endAll()
        markSpeechIdle()
    }

    // ---------------------------------------------------------------- focus

    private fun acquireFocus(): Boolean {
        synchronized(lock) {
            if (focusHolders.get() == 0) {
                val manager = audioManager ?: return false
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attributesFor(viaCarAudio, speech = false))
                    .setAcceptsDelayedFocusGain(false)
                    .setWillPauseWhenDucked(false)
                    .setOnAudioFocusChangeListener(focusListener, mainHandler)
                    .build()
                val granted = try {
                    manager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
                } catch (t: Throwable) {
                    Log.w(TAG, "Error requesting audio focus", t)
                    false
                }
                if (!granted) return false
                activeFocusRequest = request
            }
            focusHolders.incrementAndGet()
            return true
        }
    }

    private fun releaseFocus() {
        synchronized(lock) {
            if (focusHolders.get() <= 0) return
            if (focusHolders.decrementAndGet() == 0) {
                activeFocusRequest?.let { req ->
                    try {
                        audioManager?.abandonAudioFocusRequest(req)
                    } catch (t: Throwable) {
                        Log.w(TAG, "Error abandoning audio focus", t)
                    }
                }
                activeFocusRequest = null
            }
        }
    }

    // ---------------------------------------------------------------- tone session

    private fun ensureSession(): Boolean {
        synchronized(lock) {
            if (released) return false
            if (session?.isAlive == true) return true
            if (isInCall()) return false
            if (!acquireFocus()) return false
            val created = ToneSession.create(
                attributes = attributesFor(viaCarAudio, speech = false),
                initialVolume = alertVolume,
                hooks = ToneSessionHooks()
            )
            if (created == null) {
                releaseFocus()
                return false
            }
            session = created
            created.start()
            return true
        }
    }

    private fun endSession() {
        val s = synchronized(lock) { session.also { session = null } }
        s?.requestStop()
    }

    /** Runs on the session writer thread roughly every 20 ms. */
    private fun onWriterTick(s: ToneSession) {
        val threat = latest ?: return
        if (speaking) return
        val now = System.currentTimeMillis()
        if (now < nextBeepAtMs) return
        if (!policy.beepsAllowed(threat, now)) return
        s.enqueue(pcmFor(threat.category, shortPulse = true))
        nextBeepAtMs = now + geigerIntervalForBars(threat.signalBars)
    }

    private fun onSessionEnded(s: ToneSession) {
        synchronized(lock) {
            if (session === s) session = null
        }
        releaseFocus()
    }

    private inner class ToneSessionHooks : ToneSession.Hooks {
        override fun onTick(session: ToneSession) = onWriterTick(session)
        override fun canIdleOut(): Boolean = !speaking
        override fun onEnded(session: ToneSession) = onSessionEnded(session)
    }

    private class ToneSession private constructor(
        private val track: AudioTrack,
        private val hooks: Hooks
    ) : Thread("SentinelToneSession") {

        interface Hooks {
            fun onTick(session: ToneSession)
            fun canIdleOut(): Boolean
            fun onEnded(session: ToneSession)
        }

        private val queue = ConcurrentLinkedQueue<ShortArray>()
        @Volatile private var stopRequested = false

        fun enqueue(pcm: ShortArray) {
            if (pcm.isNotEmpty()) queue.add(pcm)
        }

        fun setVolume(volume: Float) {
            try {
                track.setVolume(volume.coerceIn(0f, 1f))
            } catch (_: Throwable) {
            }
        }

        fun requestStop() {
            stopRequested = true
        }

        override fun run() {
            val silence = ShortArray(CHUNK_SAMPLES)
            var lastSoundMs = SystemClock.elapsedRealtime()
            try {
                track.play()
                // Lead-in silence lets a sleeping Bluetooth stream wake before the first sound.
                track.write(ShortArray(LEAD_IN_SAMPLES), 0, LEAD_IN_SAMPLES)
                while (!stopRequested) {
                    hooks.onTick(this)
                    val tone = queue.poll()
                    if (tone != null) {
                        track.write(tone, 0, tone.size)
                        lastSoundMs = SystemClock.elapsedRealtime()
                    } else {
                        track.write(silence, 0, silence.size)
                        val idleMs = SystemClock.elapsedRealtime() - lastSoundMs
                        if (idleMs > IDLE_TIMEOUT_MS && hooks.canIdleOut()) break
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Tone session error", t)
            } finally {
                try {
                    track.pause()
                    track.flush()
                    track.stop()
                } catch (_: Throwable) {
                }
                try {
                    track.release()
                } catch (_: Throwable) {
                }
                hooks.onEnded(this)
            }
        }

        companion object {
            fun create(attributes: AudioAttributes, initialVolume: Float, hooks: Hooks): ToneSession? = try {
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                val track = AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(maxOf(minBuf, CHUNK_SAMPLES * 2 * 3))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                track.setVolume(initialVolume.coerceIn(0f, 1f))
                ToneSession(track, hooks).apply { isDaemon = true }
            } catch (t: Throwable) {
                Log.w(TAG, "Unable to create tone AudioTrack", t)
                null
            }
        }
    }

    private fun pcmFor(category: ThreatCategory, shortPulse: Boolean): ShortArray =
        synchronized(pcmCache) {
            pcmCache.getOrPut(category to shortPulse) { synthesizeSequence(notesFor(category, shortPulse)) }
        }

    companion object {
        private const val TAG = "SentinelAudioEngine"
        private const val SAMPLE_RATE = 44_100
        private const val TONE_AMPLITUDE = 0.42
        private const val GLOBAL_VOICE_SPACING_MS = 3_500L
        private const val BEEP_LOOKAHEAD_MS = 1_000L
        private const val MAX_SPEECH_MS = 8_000L
        private const val CHUNK_SAMPLES = SAMPLE_RATE / 50 // 20 ms
        private const val LEAD_IN_SAMPLES = SAMPLE_RATE * 150 / 1000
        private const val IDLE_TIMEOUT_MS = 4_000L

        fun attributesFor(viaCarAudio: Boolean, speech: Boolean): AudioAttributes =
            AudioAttributes.Builder()
                .setUsage(
                    if (viaCarAudio) AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE
                    else AudioAttributes.USAGE_ALARM
                )
                .setContentType(
                    if (speech) AudioAttributes.CONTENT_TYPE_SPEECH
                    else AudioAttributes.CONTENT_TYPE_SONIFICATION
                )
                .build()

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

        /** Distinct non-R8 tonal signatures so alerts are never confused with Ka-band radar alerts. */
        fun notesFor(category: ThreatCategory, shortPulse: Boolean): List<Pair<Double, Int>> = when (category) {
            ThreatCategory.MOBILE_PATROL_BLE ->
                if (shortPulse) listOf(880.0 to 55) else listOf(587.33 to 80, 0.0 to 35, 880.0 to 100)
            ThreatCategory.MOBILE_PATROL_ROUTER ->
                if (shortPulse) listOf(659.25 to 55) else listOf(523.25 to 75, 0.0 to 35, 659.25 to 90)
            ThreatCategory.FIXED_ALPR ->
                if (shortPulse) listOf(440.0 to 50) else listOf(440.0 to 110)
            ThreatCategory.CROWD_POLICE ->
                if (shortPulse) listOf(783.99 to 50)
                else listOf(698.46 to 65, 0.0 to 25, 523.25 to 65, 0.0 to 25, 783.99 to 85)
            ThreatCategory.CUSTOM ->
                if (shortPulse) listOf(622.25 to 50) else listOf(622.25 to 90)
            ThreatCategory.RADAR_BAND ->
                if (shortPulse) listOf(1046.5 to 45) else listOf(1046.5 to 75)
            // Subtle: one soft high chime, so an aircraft miles away never sounds like a patrol car beside you.
            ThreatCategory.POLICE_AIRCRAFT ->
                if (shortPulse) listOf(932.33 to 40) else listOf(1174.66 to 120)
        }

        fun synthesizeSequence(notes: List<Pair<Double, Int>>): ShortArray {
            val totalSamples = notes.sumOf { (SAMPLE_RATE * it.second) / 1000 }
            if (totalSamples <= 0) return ShortArray(0)
            val out = ShortArray(totalSamples)
            var offset = 0
            for ((freqHz, durationMs) in notes) {
                val count = (SAMPLE_RATE * durationMs) / 1000
                if (freqHz > 0.0) {
                    val fadeSamples = min(count / 5, (SAMPLE_RATE * 8) / 1000).coerceAtLeast(1)
                    for (i in 0 until count) {
                        val env = when {
                            i < fadeSamples -> i.toDouble() / fadeSamples
                            i > count - fadeSamples -> (count - i).toDouble() / fadeSamples
                            else -> 1.0
                        }
                        val sample = sin(2.0 * PI * freqHz * i / SAMPLE_RATE) * env * TONE_AMPLITUDE * Short.MAX_VALUE
                        if (offset + i < out.size) {
                            out[offset + i] = sample.toInt()
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        }
                    }
                }
                offset += count
            }
            return out
        }

        /** TTS-friendly label: prefers the rule's spoken label, otherwise strips punctuation. */
        fun spokenName(threat: DetectedThreat): String {
            threat.spokenLabel?.takeIf { it.isNotBlank() }?.let { return it }
            return threat.displayName
                .replace(Regex("\\(.*?\\)"), " ")
                .replace("/", " or ")
                .replace(Regex("[^A-Za-z0-9 '\\-]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun buildLostCallout(threat: DetectedThreat): String = "${spokenName(threat)} signal lost"

        private fun spokenDistance(estimate: DistanceEstimate): String? {
            if (estimate.coarse && !estimate.isExact) return estimate.band.spoken
            val feet = estimate.meters * 3.28084
            val miles = estimate.meters / 1609.344
            return if (estimate.isExact) {
                if (miles >= 0.25) {
                    String.format(Locale.US, "%.1f miles", miles)
                } else {
                    val roundedFeet = ((feet / 10.0).roundToInt().coerceAtLeast(1) * 10)
                    "$roundedFeet feet"
                }
            } else {
                if (miles >= 0.5) {
                    String.format(Locale.US, "about %.1f miles", miles)
                } else if (feet < 100.0) {
                    val roundedFeet = ((feet / 25.0).roundToInt().coerceAtLeast(1) * 25)
                    "about $roundedFeet feet"
                } else {
                    val roundedFeet = ((feet / 50.0).roundToInt().coerceAtLeast(1) * 50)
                    "about $roundedFeet feet"
                }
            }
        }

        /**
         * "Police aircraft, 3.8 miles ahead, 2 thousand feet" / "Police aircraft orbiting, 1.5 miles ahead".
         * Ground distance from the car; altitude only while it is not circling (it then stays put).
         */
        fun buildAircraftCallout(threat: DetectedThreat): String {
            val prefix = if (threat.isOrbiting) "Police aircraft orbiting" else "Police aircraft"
            val meters = threat.distanceMeters ?: threat.distanceEstimate?.meters
            val miles = meters?.let { it / 1609.344 }
            val dir = threat.direction
            val where = when (dir.relative) {
                RelativeDirection.AHEAD -> "ahead"
                RelativeDirection.AHEAD_LEFT -> "ahead left"
                RelativeDirection.AHEAD_RIGHT -> "ahead right"
                RelativeDirection.BESIDE -> when (val b = dir.relativeBearingDeg) {
                    null -> "beside you"
                    else -> if (b < 180.0) "to the right" else "to the left"
                }
                RelativeDirection.BEHIND -> "behind"
                RelativeDirection.PACING, RelativeDirection.UNKNOWN -> "away"
            }
            val position = when {
                miles == null -> "nearby"
                miles < 0.25 -> "overhead"
                else -> String.format(Locale.US, "%.1f miles %s", miles, where)
            }
            val altitude = if (threat.isOrbiting) null else threat.altitudeFeet?.let { spokenAltitude(it) }
            return listOfNotNull(prefix, position, altitude).joinToString(", ")
        }

        /** 2000 -> "2 thousand feet", 2500 -> "2 thousand 500 feet", 800 -> "800 feet". */
        fun spokenAltitude(feet: Int): String? {
            if (feet <= 0) return null
            if (feet < 1000) return "${((feet / 100.0).roundToInt() * 100).coerceAtLeast(100)} feet"
            val rounded = (feet / 500.0).roundToInt() * 500
            val thousands = rounded / 1000
            return if (rounded % 1000 == 0) "$thousands thousand feet" else "$thousands thousand 500 feet"
        }

        fun buildSpokenCallout(threat: DetectedThreat): String {
            if (threat.category == ThreatCategory.POLICE_AIRCRAFT) return buildAircraftCallout(threat)
            if (threat.passed &&
                (threat.category == ThreatCategory.MOBILE_PATROL_BLE || threat.category == ThreatCategory.MOBILE_PATROL_ROUTER)
            ) {
                return "${spokenName(threat)} passed"
            }
            val dir = threat.direction
            val hasDirectionalCallout = dir.relative != RelativeDirection.UNKNOWN &&
                (dir.source == DirectionSource.EXACT_GPS || dir.confidence >= 0.65f)

            if (hasDirectionalCallout) {
                val distPhrase = threat.distanceEstimate?.let { spokenDistance(it) }
                if (threat.category == ThreatCategory.CROWD_POLICE) {
                    val prefix = when (threat.subtype?.uppercase(Locale.US)) {
                        "POLICE_HIDING" -> "Police hiding"
                        "POLICE_WITH_MOBILE_CAMERA" -> "Mobile speed camera"
                        else -> "Police reported"
                    }
                    val crowdDist = distPhrase ?: threat.distanceMeters?.takeIf { it > 0.0 }?.let { m ->
                        spokenDistance(
                            DistanceEstimate(
                                meters = m,
                                minMeters = m,
                                maxMeters = m,
                                isExact = true,
                                source = DirectionSource.EXACT_GPS
                            )
                        )
                    }
                    return when (dir.relative) {
                        RelativeDirection.AHEAD ->
                            if (crowdDist != null) "$prefix, $crowdDist ahead" else "$prefix ahead"
                        RelativeDirection.AHEAD_LEFT ->
                            if (crowdDist != null) "$prefix, $crowdDist ahead left" else "$prefix ahead left"
                        RelativeDirection.AHEAD_RIGHT ->
                            if (crowdDist != null) "$prefix, $crowdDist ahead right" else "$prefix ahead right"
                        RelativeDirection.BESIDE -> "$prefix passing"
                        RelativeDirection.BEHIND ->
                            if (crowdDist != null) "$prefix, $crowdDist behind" else "$prefix behind"
                        RelativeDirection.PACING -> "$prefix pacing"
                        RelativeDirection.UNKNOWN -> "$prefix nearby"
                    }
                }

                val name = spokenName(threat)
                return when (dir.relative) {
                    RelativeDirection.AHEAD -> when {
                        dir.isFastClosing -> "$name oncoming"
                        distPhrase != null -> "$name ahead, $distPhrase"
                        else -> "$name ahead"
                    }
                    RelativeDirection.AHEAD_LEFT ->
                        if (distPhrase != null) "$name ahead left, $distPhrase" else "$name ahead left"
                    RelativeDirection.AHEAD_RIGHT ->
                        if (distPhrase != null) "$name ahead right, $distPhrase" else "$name ahead right"
                    RelativeDirection.BESIDE -> "$name passing"
                    RelativeDirection.BEHIND -> "$name behind"
                    RelativeDirection.PACING -> "$name pacing"
                    RelativeDirection.UNKNOWN -> "$name nearby"
                }
            }

            val strengthWord = when {
                threat.signalBars >= 6 -> "strong"
                threat.trend == ApproachTrend.APPROACHING -> "approaching"
                else -> "nearby"
            }
            return when (threat.category) {
                ThreatCategory.MOBILE_PATROL_BLE,
                ThreatCategory.MOBILE_PATROL_ROUTER,
                ThreatCategory.CUSTOM,
                ThreatCategory.RADAR_BAND -> "${spokenName(threat)}, $strengthWord"
                ThreatCategory.FIXED_ALPR -> "${spokenName(threat)} nearby"
                ThreatCategory.POLICE_AIRCRAFT -> buildAircraftCallout(threat)
                ThreatCategory.CROWD_POLICE -> {
                    val distMiles = (threat.distanceMeters ?: 0.0) / 1609.344
                    val prefix = when (threat.subtype?.uppercase(Locale.US)) {
                        "POLICE_HIDING" -> "Police hiding"
                        "POLICE_WITH_MOBILE_CAMERA" -> "Mobile speed camera"
                        else -> "Police reported"
                    }
                    val where = if (threat.trend == ApproachTrend.APPROACHING) "ahead" else "away"
                    if (distMiles >= 0.1) {
                        String.format(Locale.US, "%s %.1f miles %s", prefix, distMiles, where)
                    } else {
                        if (where == "ahead") "$prefix ahead" else "$prefix nearby"
                    }
                }
            }
        }
    }
}
