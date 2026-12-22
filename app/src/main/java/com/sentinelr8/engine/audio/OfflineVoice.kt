package com.sentinelr8.engine.audio

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

/**
 * Picks a voice that speaks on the phone itself. Some voices, possibly the phone's default one,
 * are made on the maker's server, which would receive every alert that is spoken.
 */
object OfflineVoice {

    /**
     * True when a voice certainly speaks on the phone. Google's "en-US-language" entries say they
     * need no network, but they only stand in for a voice the engine picks itself, and that can be
     * a server one ("For default lang en-us is name en-US-language (en-us-x-iog-server)").
     */
    fun speaksOffline(name: String, needsNetwork: Boolean): Boolean = !needsNetwork && !name.endsWith("-language")

    data class Option(val name: String, val locale: Locale, val needsNetwork: Boolean, val installed: Boolean = true)

    /**
     * [preferred] (the driver's choice), else [current] (what the phone would use), else an
     * English voice with US English first. Null when every one of them needs a network or a download.
     */
    fun pick(options: List<Option>, preferred: String, current: String?): String? {
        val usable = options.filter { speaksOffline(it.name, it.needsNetwork) && it.installed }
        val chosen = usable.firstOrNull { it.name == preferred }
            ?: usable.firstOrNull { it.name == current && it.isEnglish }
            ?: usable.filter { it.isEnglish }.minWithOrNull(compareBy({ it.locale.country != "US" }, { it.name }))
        return chosen?.name
    }

    private val Option.isEnglish: Boolean get() = locale.language == "en"

    /** Makes [engine] speak with [pick]'s voice. False: there is none, so nothing may be spoken. */
    fun select(engine: TextToSpeech, preferred: String): Boolean = runCatching {
        engine.setLanguage(Locale.US)
        val voices = engine.voices.orEmpty()
        val name = pick(voices.map(::option), preferred, engine.voice?.name)
        val voice = voices.firstOrNull { it.name == name } ?: return false
        engine.setVoice(voice) == TextToSpeech.SUCCESS
    }.getOrDefault(false)

    private fun option(v: Voice) = Option(
        name = v.name,
        locale = v.locale,
        needsNetwork = v.isNetworkConnectionRequired,
        installed = TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in v.features.orEmpty()
    )
}
