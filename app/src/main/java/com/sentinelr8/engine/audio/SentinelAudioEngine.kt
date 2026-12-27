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
import android.os.Process
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.sentinelr8.Edition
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
import com.sentinelr8.engine.cameras.CameraMap
import com.sentinelr8.engine.readiness.StatusSpeech
import java.util.Locale
import com.sentinelr8.domain.model.VoiceVerbosity
import com.sentinelr8.domain.model.RangeBand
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
 *  - The engine's own timers (voice spacing, Geiger cadence, speech watchdog) run on the monotonic
 *    clock, so a wall-clock correction can never silence it; [AlertPolicy] gets the caller's time.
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
    /** Android Auto is projecting (Android Auto mode, opt-in): callouts use the full wording. */
    @Volatile var projecting: Boolean = false
    private var appliedRate = DEFAULT_SPEECH_RATE
    private var appliedVoice = ""
    @Volatile private var speaking = false
    /** Monotonic ([SystemClock.elapsedRealtime]) time the current speech last showed progress. */
    @Volatile private var speakingSinceMs = 0L
    /** Monotonic time of the last chime + callout. */
    @Volatile private var lastGlobalVoiceMs = -GLOBAL_VOICE_SPACING_MS
    /** Monotonic time of the next Geiger pulse. */
    @Volatile private var nextBeepAtMs = 0L
    /** Monotonic time until which Geiger beeps may not re-take focus after a transient focus loss. */
    @Volatile private var beepFocusBackoffUntilMs = 0L
    @Volatile private var viaCarAudio = true
    @Volatile private var alertVolume = 0.85f
    /** Bumped whenever speech is stopped, so a callout scheduled before the stop is not spoken. */
    private val speechEpoch = AtomicInteger(0)

    /** A "signal lost" cue that had to wait for the current sentence (or the voice spacing). */
    private var pendingLost: DetectedThreat? = null
    private var pendingLostUntilMs = 0L

    private val focusHolders = AtomicInteger(0)
    private var activeFocusRequest: AudioFocusRequest? = null
    private var session: ToneSession? = null
    @Volatile private var tts: TextToSpeech? = null

    /** One focus reference for all scheduled / playing callouts, however many overlap. */
    private val speechGate = SpeechFocusGate(acquireFocus = { acquireFocus() }, releaseFocus = { releaseFocus() })

    private val pcmCache = HashMap<Pair<ThreatCategory, Boolean>, ShortArray>()

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                Log.i(TAG, "Audio focus lost ($change); silencing alerts")
                if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                    // Another app (voice assistant, exclusive prompt) needs the speaker briefly: Geiger
                    // beeps must not grab focus back a second later. New announcements still may.
                    beepFocusBackoffUntilMs = SystemClock.elapsedRealtime() + TRANSIENT_LOSS_BEEP_BACKOFF_MS
                }
                endSession()
                stopSpeech()
            }
        }
    }

    /** The speech engine started but has no English voice (or did not start at all). */
    @Volatile
    var voiceMissing: Boolean = false
        private set

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS && !released) {
                    val result = chooseVoiceLanguage()
                    tts?.setSpeechRate(DEFAULT_SPEECH_RATE)
                    tts?.setAudioAttributes(attributesFor(viaCarAudio, speech = true))
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            // A queued callout has started: the stuck-speech watchdog restarts from here.
                            speakingSinceMs = SystemClock.elapsedRealtime()
                        }

                        override fun onDone(utteranceId: String?) = onUtteranceFinished(utteranceId)

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) = onUtteranceFinished(utteranceId)

                        override fun onError(utteranceId: String?, errorCode: Int) = onUtteranceFinished(utteranceId)

                        override fun onStop(utteranceId: String?, interrupted: Boolean) =
                            onUtteranceFinished(utteranceId)
                    })
                    ttsReady = result
                    voiceMissing = !result
                } else {
                    ttsReady = false
                    voiceMissing = !released
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "TextToSpeech initialization failed", t)
            ttsReady = false
            voiceMissing = true
        }
    }

    /** US English, else the phone's own English. False when neither is installed (or works offline). */
    private fun chooseVoiceLanguage(): Boolean {
        val engine = tts ?: return false
        if (Edition.SPEAKS_OFFLINE_ONLY) return OfflineVoice.select(engine, appliedVoice)
        fun set(locale: Locale): Boolean = runCatching { engine.setLanguage(locale) }
            .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED) >= TextToSpeech.LANG_AVAILABLE
        return set(Locale.US) || (Locale.getDefault().language == "en" && set(Locale.getDefault())) || set(Locale.UK)
    }

    /** Looks again after the driver may have installed a voice. */
    @Synchronized
    fun recheckVoice() {
        if (released || ttsReady || !voiceMissing) return
        if (chooseVoiceLanguage()) {
            voiceMissing = false
            ttsReady = true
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
        applyVoice(settings)
        // Runs on every tick, audible threat or not: a speech engine that never reports back must
        // not keep music ducked (and the tone session streaming) after the alert is gone.
        expireStuckSpeech()

        val silence = threat?.let { silenceReason(it, settings, quietRideActive) }
        if (threat != null && silence != null) reportDecision("silent:$silence", threat)
        if (threat == null || silence != null) {
            latest = null
            val inCall = isInCall()
            if (inCall || isUserSilenced(settings)) {
                // Master Mute (or Visual Only / zero volume) silences the sentence being spoken and any
                // chime still queued, and gives the music its volume back right away.
                endSession()
                if (speaking || !speechGate.isIdle) stopSpeech()
            }
            return
        }
        latest = threat
        val mono = SystemClock.elapsedRealtime()

        if (policy.shouldAnnounce(threat, nowMs) && mono - lastGlobalVoiceMs >= GLOBAL_VOICE_SPACING_MS) {
            // A faint, steady router-only hit gets a soft chirp; it is voiced once it is stronger
            // (+2 bars re-announces) or approaching.
            val voice = AlertPolicy.voiceAllowed(threat)
            val chime = pcmFor(threat.category, shortPulse = !voice)
            if (!playTone(chime)) {
                reportDecision("tone-failed", threat)
                return
            }
            reportDecision(if (voice) "voice" else "chirp", threat)
            policy.markAnnounced(threat, nowMs)
            lastGlobalVoiceMs = mono
            nextBeepAtMs = mono + geigerIntervalForBars(threat.signalBars)
            if (voice && settings.audioMode == AudioMode.VOICE_AND_TONES && ttsReady) {
                val phrase = buildSpokenCallout(threat, VoiceStyle.of(settings, projecting))
                val chimeMs = chime.size * 1000L / SAMPLE_RATE
                val flush = AlertPolicy.isPriorityCallout(threat)
                scheduleSpeech(phrase, flush, chimeMs + 60L, threatId = threat.id)
            }
            return
        }

        if (policy.beepsAllowed(threat, nowMs) &&
            mono >= nextBeepAtMs - BEEP_LOOKAHEAD_MS &&
            mono >= beepFocusBackoffUntilMs
        ) {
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
        expireStuckSpeech()
        val mono = SystemClock.elapsedRealtime()
        policy.takeLost(activeIds, nowMs)
            .firstOrNull { isAudible(it, settings, quietRideActive) }
            ?.let {
                pendingLost = it
                pendingLostUntilMs = mono + LOST_CUE_MAX_WAIT_MS
            }
        val lost = pendingLost ?: return
        // A cue that waited behind another callout is played when that one is done, unless it is
        // stale, the track came back, or it is no longer audible (muted meanwhile, call, Quiet Ride).
        if (mono > pendingLostUntilMs || lost.id in activeIds || !isAudible(lost, settings, quietRideActive)) {
            pendingLost = null
            return
        }
        if (speaking || mono - lastGlobalVoiceMs < GLOBAL_VOICE_SPACING_MS) return
        val pulse = pcmFor(lost.category, shortPulse = true)
        if (!playTone(pulse)) return
        pendingLost = null
        lastGlobalVoiceMs = mono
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
    @Synchronized
    fun forgetThreat(threatId: String) {
        policy.forget(threatId)
        if (pendingLost?.id == threatId) pendingLost = null
        // Stop its Geiger pulses now rather than at the next tick; a callout for it that is still
        // waiting behind its chime is dropped by speak().
        if (latest?.id == threatId) latest = null
        // Stop the sentence about it, but only if nothing about another threat is queued behind it.
        val sole = speechGate.soleUtteranceId()
        if (sole != null && threatIdOf(sole) == threatId) stopSpeech()
    }

    /**
     * Says a short status line (the readiness check). Same rules as alert voice (Master Mute,
     * Visual Only, tones-only, zero volume and calls keep it silent), but it never competes with
     * an alert: while a threat is audible, being spoken or was just announced it reports [StatusSpeech.BUSY]
     * and the caller tries again later. Quiet Ride does not apply: the driver asked for this line.
     *
     * With [chime] the line is a small alert of its own: that category's tone comes first, and is
     * all there is in tones-only mode or without a speech engine.
     */
    @Synchronized
    fun speakStatus(phrase: String, settings: SentinelSettings, chime: ThreatCategory? = null): StatusSpeech {
        if (released) return StatusSpeech.SILENCED
        val voice = settings.audioMode == AudioMode.VOICE_AND_TONES
        if (isUserSilenced(settings) || (!voice && chime == null)) return StatusSpeech.SILENCED
        if (isInCall()) return StatusSpeech.SILENCED
        // The speech engine binds a few seconds after START: wait for it (the caller gives up after
        // its own retry window if it never comes).
        if (!ttsReady && chime == null) return StatusSpeech.BUSY
        applyRouting(settings.alertsViaCarAudio)
        applyVolume(settings.alertVolume)
        applyVoice(settings)
        expireStuckSpeech()
        val mono = SystemClock.elapsedRealtime()
        if (latest != null || pendingLost != null || speaking || !speechGate.isIdle ||
            mono - lastGlobalVoiceMs < GLOBAL_VOICE_SPACING_MS
        ) return StatusSpeech.BUSY
        // A moment of silence opens the tone session: it takes audio focus (music ducks) and holds
        // it until the sentence is done, exactly like the chime before an alert callout.
        val leadIn = chime?.let { pcmFor(it, shortPulse = false) } ?: statusLeadIn
        if (!playTone(leadIn)) return StatusSpeech.BUSY
        lastGlobalVoiceMs = mono
        if (voice && ttsReady) scheduleSpeech(phrase, flush = false, delayMs = leadIn.size * 1000L / SAMPLE_RATE + 60L)
        return StatusSpeech.SPOKEN
    }

    private val statusLeadIn = ShortArray((SAMPLE_RATE * STATUS_LEAD_IN_MS / 1000L).toInt())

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
        speechEpoch.incrementAndGet()
        speechGate.endAll()
        speaking = false
        pendingLost = null
        while (focusHolders.get() > 0) releaseFocus()
        policy.clear()
    }

    // ---------------------------------------------------------------- gating

    private fun isAudible(threat: DetectedThreat, settings: SentinelSettings, quietRideActive: Boolean): Boolean =
        silenceReason(threat, settings, quietRideActive) == null

    /** Why [threat] is not sounded, or null when it is audible. Logged to the drive log on change. */
    private fun silenceReason(threat: DetectedThreat, settings: SentinelSettings, quietRideActive: Boolean): String? {
        if (settings.masterMuted) return "master-mute"
        if (settings.audioMode == AudioMode.VISUAL_ONLY) return "visual-only"
        if (settings.alertVolume <= 0.01f) return "volume-zero"
        if (threat.isLockedOut) return "locked-out"
        if (threat.isMuted) return "muted"
        if (threat.hudOnly) return "hud-only"
        if (settings.isSoundOff(threat.category)) return "type-sound-off"
        if (CameraMap.isMapCamera(threat) && !settings.cameraMapSoundEnabled) return "camera-map-shown-only"
        if (AlertPolicy.isRouteSuppressed(threat)) return "off-route"
        // The physical Uniden R8 in the car is already alerting; never double-beep or echo it on the phone.
        if (threat.source == SignalSource.UNIDEN_R8) return "r8-self"
        if (quietRideActive && threat.confidence != ConfidenceLevel.HIGH) return "quiet-ride"
        // Crowd reports behind the car are shown on the HUD only.
        if (threat.category == ThreatCategory.CROWD_POLICE && threat.trend == ApproachTrend.RECEDING) return "crowd-behind"
        if (isInCall()) return "in-call"
        return null
    }

    /**
     * Drive-log hook: (decision, threat) whenever the decision for the top threat changes, e.g.
     * "voice", "chirp", or "silent:<reason>". Lets a missed alert be diagnosed after the drive.
     */
    @Volatile var decisionListener: ((String, DetectedThreat) -> Unit)? = null
    private var lastDecisionKey: String? = null

    private fun reportDecision(decision: String, threat: DetectedThreat) {
        val key = threat.id + "|" + decision
        if (key == lastDecisionKey) return
        lastDecisionKey = key
        runCatching { decisionListener?.invoke(decision, threat) }
    }

    /** The driver turned alert audio off altogether (as opposed to this threat being quiet). */
    private fun isUserSilenced(settings: SentinelSettings): Boolean =
        settings.masterMuted || settings.audioMode == AudioMode.VISUAL_ONLY || settings.alertVolume <= 0.01f

    private fun isInCall(): Boolean {
        val manager = audioManager ?: return false
        val mode = try {
            manager.mode
        } catch (_: Throwable) {
            return false
        }
        return mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE ||
            mode == MODE_CALL_SCREENING ||
            mode == MODE_CALL_REDIRECT ||
            mode == MODE_COMMUNICATION_REDIRECT
    }

    /** Voice and speech rate from Setup > Voice (the defaults are the original voice and 1.12x). */
    private fun applyVoice(settings: SentinelSettings) {
        val engine = tts ?: return
        if (!ttsReady) return
        val rate = settings.speechRate.takeIf { it.isFinite() }?.coerceIn(MIN_SPEECH_RATE, MAX_SPEECH_RATE) ?: DEFAULT_SPEECH_RATE
        if (rate != appliedRate) {
            runCatching { engine.setSpeechRate(rate) }
            appliedRate = rate
        }
        val name = settings.ttsVoiceName
        if (name != appliedVoice) {
            appliedVoice = name
            if (Edition.SPEAKS_OFFLINE_ONLY) {
                if (!OfflineVoice.select(engine, name)) {
                    ttsReady = false
                    voiceMissing = true
                }
                return
            }
            runCatching {
                val voice = if (name.isEmpty()) null else engine.voices?.firstOrNull { it.name == name }
                // An uninstalled voice falls back to the default US English voice.
                if (voice != null) engine.voice = voice else engine.setLanguage(Locale.US)
            }
        }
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
        // Reserve and raise the flag together: a late engine callback settling the gate on a binder
        // thread must not clear `speaking` for this callout (markSpeechIdle holds the same monitor).
        synchronized(speechGate) {
            speechGate.reserve()
            speaking = true
            speakingSinceMs = SystemClock.elapsedRealtime()
        }
        val epoch = speechEpoch.get()
        mainHandler.postDelayed({ speak(phrase, flush, epoch, threatId) }, delayMs)
    }

    private fun speak(phrase: String, flush: Boolean, epoch: Int, threatId: String? = null) {
        if (released || !ttsReady || epoch != speechEpoch.get()) {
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
        val utteranceId = utteranceIdFor(threatId)
        speechGate.begin(utteranceId, flush)
        speakingSinceMs = SystemClock.elapsedRealtime()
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
        // Into the drive recording: that something was spoken, and for which alert (empty for a status phrase).
        com.sentinelr8.engine.diagnostics.DriveProbe.note("SAID", "${threatId ?: ""},${if (result == TextToSpeech.SUCCESS) 1 else 0}")
        if (result != TextToSpeech.SUCCESS) onUtteranceFinished(utteranceId)
    }

    /** Speech-engine callback (binder thread): beeps resume once the last queued callout is done. */
    private fun onUtteranceFinished(utteranceId: String?) {
        if (speechGate.end(utteranceId ?: "")) markSpeechIdle()
    }

    private fun markSpeechIdle() {
        synchronized(speechGate) {
            // Re-checked under the gate's monitor: a callout scheduled meanwhile keeps it speaking.
            if (speaking && speechGate.isIdle) {
                speaking = false
                // Give the next Geiger pulse a little breathing room after the utterance.
                nextBeepAtMs = SystemClock.elapsedRealtime() + 600L
            }
        }
    }

    private fun stopSpeech() {
        speechEpoch.incrementAndGet()
        try {
            tts?.stop()
        } catch (_: Throwable) {
        }
        speechGate.endAll()
        markSpeechIdle()
    }

    /**
     * The speech engine never reported back (engine crash or rebind, a missing onStop): stop
     * waiting for it, so beeps resume, the tone session can idle out and focus is given back.
     */
    private fun expireStuckSpeech() {
        if (!speaking && speechGate.isIdle) return
        if (!isSpeechStale()) return
        Log.w(TAG, "Speech engine silent for over ${MAX_SPEECH_MS} ms; releasing speech focus")
        speechGate.endAll()
        markSpeechIdle()
    }

    private fun isSpeechStale(): Boolean = SystemClock.elapsedRealtime() - speakingSinceMs > MAX_SPEECH_MS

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
            if (session?.isAccepting == true) return true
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

    /**
     * Queues [pcm] on the running tone session, starting one if needed. A session that idled out
     * between the check and the enqueue refuses the tone, and a fresh session plays it instead.
     */
    private fun playTone(pcm: ShortArray): Boolean {
        synchronized(lock) {
            repeat(2) {
                if (!ensureSession()) return false
                if (session?.enqueue(pcm) == true) {
                    // Into the drive recording: a tone was played, and which alert was the latest then.
                    com.sentinelr8.engine.diagnostics.DriveProbe.note("TONE", latest?.id ?: "")
                    return true
                }
                // Closing: its own end callback releases its focus reference.
                session = null
            }
            return false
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
        val now = SystemClock.elapsedRealtime()
        if (now < nextBeepAtMs) return
        if (!policy.beepsAllowed(threat, System.currentTimeMillis())) return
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
        override fun canIdleOut(): Boolean = (!speaking && speechGate.isIdle) || isSpeechStale()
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
        private val queueLock = Any()
        @Volatile private var stopRequested = false
        /** Set (under [queueLock]) once the session will not play anything more. */
        @Volatile private var closing = false

        /** Running and still taking tones. */
        val isAccepting: Boolean
            get() = !closing && isAlive

        /** False when the session is closing and [pcm] would never be played. */
        fun enqueue(pcm: ShortArray): Boolean {
            if (pcm.isEmpty()) return true
            synchronized(queueLock) {
                if (closing) return false
                queue.add(pcm)
                return true
            }
        }

        fun setVolume(volume: Float) {
            try {
                track.setVolume(volume.coerceIn(0f, 1f))
            } catch (_: Throwable) {
            }
        }

        fun requestStop() {
            synchronized(queueLock) { closing = true }
            stopRequested = true
            // Interrupts a blocking write so the sound stops now (call, focus loss, Master Mute)
            // instead of after the tone in flight.
            try {
                track.pause()
            } catch (_: Throwable) {
            }
        }

        override fun run() {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            } catch (_: Throwable) {
            }
            val silence = ShortArray(CHUNK_SAMPLES)
            var lastSoundMs = SystemClock.elapsedRealtime()
            try {
                if (stopRequested) return
                track.play()
                // Lead-in silence lets a sleeping Bluetooth stream wake before the first sound.
                if (track.write(ShortArray(LEAD_IN_SAMPLES), 0, LEAD_IN_SAMPLES) < 0) return
                while (!stopRequested) {
                    hooks.onTick(this)
                    val tone = queue.poll()
                    val written = if (tone != null) {
                        track.write(tone, 0, tone.size).also { lastSoundMs = SystemClock.elapsedRealtime() }
                    } else {
                        track.write(silence, 0, silence.size)
                    }
                    if (written < 0) {
                        // Dead or invalid track (audio server restart, device change): a failed write
                        // returns at once, so looping on it would spin a core. The next alert opens a
                        // fresh session.
                        Log.w(TAG, "Tone session write failed ($written); closing")
                        break
                    }
                    if (tone == null &&
                        SystemClock.elapsedRealtime() - lastSoundMs > IDLE_TIMEOUT_MS &&
                        hooks.canIdleOut()
                    ) {
                        val idle = synchronized(queueLock) {
                            if (queue.isEmpty()) closing = true
                            closing
                        }
                        if (idle) break
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Tone session error", t)
            } finally {
                synchronized(queueLock) { closing = true }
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

            fun create(attributes: AudioAttributes, initialVolume: Float, hooks: Hooks): ToneSession? {
                var track: AudioTrack? = null
                return try {
                    track = buildTrack(attributes)
                    track.setVolume(initialVolume.coerceIn(0f, 1f))
                    ToneSession(track, hooks).apply { isDaemon = true }
                } catch (t: Throwable) {
                    Log.w(TAG, "Unable to create tone AudioTrack", t)
                    try {
                        track?.release()
                    } catch (_: Throwable) {
                    }
                    null
                }
            }

            private fun buildTrack(attributes: AudioAttributes): AudioTrack {
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                return AudioTrack.Builder()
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
            }
        }
    }

    private fun pcmFor(category: ThreatCategory, shortPulse: Boolean): ShortArray =
        synchronized(pcmCache) {
            pcmCache.getOrPut(category to shortPulse) { synthesizeSequence(notesFor(category, shortPulse)) }
        }

    companion object {
        const val DEFAULT_SPEECH_RATE = 1.12f
        const val MIN_SPEECH_RATE = 0.7f
        const val MAX_SPEECH_RATE = 1.8f

        private const val TAG = "SentinelAudioEngine"
        private const val SAMPLE_RATE = 44_100
        private const val TONE_AMPLITUDE = 0.42
        private const val GLOBAL_VOICE_SPACING_MS = 3_500L
        private const val STATUS_LEAD_IN_MS = 150L
        private const val BEEP_LOOKAHEAD_MS = 1_000L
        private const val MAX_SPEECH_MS = 8_000L
        private const val CHUNK_SAMPLES = SAMPLE_RATE / 50 // 20 ms
        private const val LEAD_IN_SAMPLES = SAMPLE_RATE * 150 / 1000
        private const val IDLE_TIMEOUT_MS = 4_000L
        /** How long a "signal lost" cue may wait behind another callout before it is dropped. */
        private const val LOST_CUE_MAX_WAIT_MS = 15_000L
        private const val TRANSIENT_LOSS_BEEP_BACKOFF_MS = 10_000L

        // AudioManager modes added after minSdk 29 (values inlined, so safe on older releases).
        private const val MODE_CALL_SCREENING = 4 // API 30
        private const val MODE_CALL_REDIRECT = 5 // API 33
        private const val MODE_COMMUNICATION_REDIRECT = 6 // API 33

        private const val UTTERANCE_TAG_SEPARATOR = '#'

        /** "<threat id>#<uuid>" for a callout about one threat, so a dismissal can find its sentence. */
        fun utteranceIdFor(threatId: String?): String =
            "${threatId.orEmpty()}$UTTERANCE_TAG_SEPARATOR${UUID.randomUUID()}"

        /** The threat id an [utteranceIdFor] id was made for, or null for an untagged one. */
        fun threatIdOf(utteranceId: String): String? =
            utteranceId.substringBeforeLast(UTTERANCE_TAG_SEPARATOR, missingDelimiterValue = "").takeIf { it.isNotEmpty() }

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

        private fun spokenDistance(estimate: DistanceEstimate, style: VoiceStyle = VoiceStyle.DEFAULT): String? {
            if (style.verbosity != VoiceVerbosity.FULL) return null
            if (style.metric) return spokenDistanceMetric(estimate)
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

        private fun spokenDistanceMetric(estimate: DistanceEstimate): String? {
            if (estimate.coarse && !estimate.isExact) {
                return when (estimate.band) {
                    RangeBand.NEAR -> "close"
                    RangeBand.MID -> "within 100 meters"
                    RangeBand.FAR -> null
                }
            }
            val m = estimate.meters
            return if (estimate.isExact) {
                if (m >= 400.0) String.format(Locale.US, "%.1f kilometers", m / 1000.0)
                else "${((m / 10.0).roundToInt().coerceAtLeast(1) * 10)} meters"
            } else {
                if (m >= 800.0) String.format(Locale.US, "about %.1f kilometers", m / 1000.0)
                else if (m < 30.0) "about ${((m / 10.0).roundToInt().coerceAtLeast(1) * 10)} meters"
                else "about ${((m / 25.0).roundToInt().coerceAtLeast(1) * 25)} meters"
            }
        }

        /** "1.0 miles" / "1.6 kilometers". */
        private fun spokenRange(miles: Double, style: VoiceStyle): String =
            if (style.metric) String.format(Locale.US, "%.1f kilometers", miles * 1.609344)
            else String.format(Locale.US, "%.1f miles", miles)

        /** Name-only wording: what it is, nothing else. */
        private fun nameOnlyCallout(threat: DetectedThreat): String = when (threat.category) {
            ThreatCategory.POLICE_AIRCRAFT -> if (threat.isOrbiting) "Police aircraft orbiting" else "Police aircraft"
            ThreatCategory.CROWD_POLICE -> crowdPrefix(threat)
            else -> if (threat.passed &&
                (threat.category == ThreatCategory.MOBILE_PATROL_BLE || threat.category == ThreatCategory.MOBILE_PATROL_ROUTER)
            ) "${spokenName(threat)} passed" else spokenName(threat)
        }

        private fun crowdPrefix(threat: DetectedThreat): String = when (threat.subtype?.uppercase(Locale.US)) {
            "POLICE_HIDING" -> "Police hiding"
            "POLICE_WITH_MOBILE_CAMERA" -> "Mobile speed camera"
            else -> "Police reported"
        }

        /**
         * "Police aircraft, 3.8 miles ahead, 2 thousand feet" / "Police aircraft orbiting, 1.5 miles ahead".
         * Ground distance from the car; altitude only while it is not circling (it then stays put).
         */
        fun buildAircraftCallout(threat: DetectedThreat, style: VoiceStyle = VoiceStyle.DEFAULT): String {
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
                style.verbosity != VoiceVerbosity.FULL -> where
                else -> spokenRange(miles, style) + " " + where
            }
            val altitude = if (threat.isOrbiting || style.verbosity != VoiceVerbosity.FULL) null
            else threat.altitudeFeet?.let { spokenAltitude(it) }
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

        fun buildSpokenCallout(threat: DetectedThreat, style: VoiceStyle = VoiceStyle.DEFAULT): String {
            if (style.verbosity == VoiceVerbosity.NAME_ONLY) return nameOnlyCallout(threat)
            if (threat.category == ThreatCategory.POLICE_AIRCRAFT) return buildAircraftCallout(threat, style)
            if (threat.passed &&
                (threat.category == ThreatCategory.MOBILE_PATROL_BLE || threat.category == ThreatCategory.MOBILE_PATROL_ROUTER)
            ) {
                return "${spokenName(threat)} passed"
            }
            val dir = threat.direction
            val hasDirectionalCallout = dir.relative != RelativeDirection.UNKNOWN &&
                (dir.source == DirectionSource.EXACT_GPS || dir.confidence >= 0.65f)

            if (hasDirectionalCallout) {
                val distPhrase = threat.distanceEstimate?.let { spokenDistance(it, style) }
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
                            ),
                            style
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
                ThreatCategory.POLICE_AIRCRAFT -> buildAircraftCallout(threat, style)
                ThreatCategory.CROWD_POLICE -> {
                    val distMiles = (threat.distanceMeters ?: 0.0) / 1609.344
                    val prefix = when (threat.subtype?.uppercase(Locale.US)) {
                        "POLICE_HIDING" -> "Police hiding"
                        "POLICE_WITH_MOBILE_CAMERA" -> "Mobile speed camera"
                        else -> "Police reported"
                    }
                    val where = if (threat.trend == ApproachTrend.APPROACHING) "ahead" else "away"
                    if (distMiles >= 0.1 && style.verbosity == VoiceVerbosity.FULL) {
                        "$prefix ${spokenRange(distMiles, style)} $where"
                    } else {
                        if (where == "ahead") "$prefix ahead" else "$prefix nearby"
                    }
                }
            }
        }
    }
}
