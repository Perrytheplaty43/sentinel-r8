package com.sentinelr8.engine.audio

import com.sentinelr8.engine.audio.OfflineVoice.Option
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OfflineVoiceTest {
    private val usNetwork = Option("en-us-x-network", Locale.US, needsNetwork = true)
    private val usLocal = Option("en-us-x-local", Locale.US, needsNetwork = false)
    private val usNotInstalled = Option("en-us-a-download", Locale.US, needsNetwork = false, installed = false)
    private val ukLocal = Option("en-gb-x-local", Locale.UK, needsNetwork = false)
    private val german = Option("de-de-x-local", Locale.GERMANY, needsNetwork = false)

    @Test
    fun aNetworkVoiceIsNeverChosen() {
        val all = listOf(usNetwork, usNotInstalled, ukLocal, usLocal, german)
        assertEquals("The phone's default needs a network", "en-us-x-local", OfflineVoice.pick(all, "", "en-us-x-network"))
        assertEquals("So does the stored choice", "en-us-x-local", OfflineVoice.pick(all, "en-us-x-network", null))
        assertEquals("en-gb-x-local", OfflineVoice.pick(listOf(usNetwork, ukLocal), "", "en-us-x-network"))
    }

    @Test
    fun theDriversChoiceThenThePhonesOwnVoiceComeFirst() {
        val all = listOf(usLocal, ukLocal, german)
        assertEquals("en-gb-x-local", OfflineVoice.pick(all, "en-gb-x-local", "en-us-x-local"))
        assertEquals("en-gb-x-local", OfflineVoice.pick(all, "removed-voice", "en-gb-x-local"))
        assertEquals("English text needs an English voice", "en-us-x-local", OfflineVoice.pick(all, "", "de-de-x-local"))
    }

    /** Seen on Google's engine: listed as offline, but resolved to en-us-x-iog-server. */
    @Test
    fun aStandInForAnotherVoiceIsNotTrusted() {
        val standIn = Option("en-US-language", Locale.US, needsNetwork = false)
        assertEquals("en-us-x-local", OfflineVoice.pick(listOf(standIn, usLocal), "", "en-US-language"))
        assertEquals("en-us-x-local", OfflineVoice.pick(listOf(standIn, usLocal), "en-US-language", null))
        assertNull(OfflineVoice.pick(listOf(standIn), "", "en-US-language"))
    }

    @Test
    fun noneMeansTonesOnly() {
        assertNull(OfflineVoice.pick(listOf(usNetwork, usNotInstalled, german), "", "en-us-x-network"))
        assertNull(OfflineVoice.pick(emptyList(), "", null))
    }
}
