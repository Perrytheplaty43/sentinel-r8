package com.sentinelr8.engine.readiness

import com.sentinelr8.Edition
import com.sentinelr8.domain.model.AudioMode
import com.sentinelr8.domain.model.CrowdLinkState
import com.sentinelr8.domain.model.SentinelHudState
import com.sentinelr8.domain.model.SentinelSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadinessCheckTest {

    private val now = 1_000_000L

    private fun state(
        gps: Boolean = true,
        r8Enabled: Boolean = true,
        r8Status: String = "Live",
        crowd: CrowdLinkState = CrowdLinkState.OK,
        adsb: String = "ADS-B OK",
        ble: Boolean = true,
        wifi: Boolean = true,
        locationOn: Boolean = true,
        settings: SentinelSettings = SentinelSettings(unidenR8Enabled = r8Enabled)
    ) = SentinelHudState(
        isScanning = true,
        bleActive = ble,
        wifiActive = wifi,
        locationServicesEnabled = locationOn,
        locationTimestampMs = if (gps) now - 1_000L else null,
        settings = settings,
        crowdState = crowd,
        unidenR8Status = r8Status,
        adsbStatus = adsb
    )

    @Test
    fun everythingUpIsReadyAndSaysSo() {
        val r = ReadinessCheck.evaluate(state(), now)
        assertTrue(r.allReady)
        assertEquals(listOf(ReadinessPart.RF, ReadinessPart.GPS, ReadinessPart.R8, ReadinessPart.CROWD, ReadinessPart.AIR), r.parts.map { it.part })
        assertEquals("${Edition.SHORT_NAME} ready. All systems online.", ReadinessCheck.summaryPhrase(r))
        assertTrue(r.parts.all { it.problem == null })
    }

    @Test
    fun onlyPartsTheDriverTurnedOnAreChecked() {
        val settings = SentinelSettings(unidenR8Enabled = false, crowdEnabled = false, adsbEnabled = false)
        val r = ReadinessCheck.evaluate(state(settings = settings, crowd = CrowdLinkState.OFF, adsb = "Idle"), now)
        assertEquals(listOf(ReadinessPart.RF, ReadinessPart.GPS), r.parts.map { it.part })
        assertTrue(r.allReady)
    }

    @Test
    fun missingPartsAreNamedInTheSpokenSummaryAndOnTheCard() {
        val r = ReadinessCheck.evaluate(state(gps = false, r8Status = "Connecting R8-1234..."), now)
        assertFalse(r.allReady)
        assertEquals("${Edition.SHORT_NAME} armed, but no GPS yet and R8 not connected.", ReadinessCheck.summaryPhrase(r))
        assertEquals("no fix yet", r.missing.first { it.part == ReadinessPart.GPS }.problem)
        assertEquals("searching", r.missing.first { it.part == ReadinessPart.R8 }.problem)

        val three = ReadinessCheck.evaluate(state(gps = false, r8Status = "Bluetooth off", crowd = CrowdLinkState.NO_PLUGIN), now)
        assertEquals(
            "${Edition.SHORT_NAME} armed, but no GPS yet, R8 not connected, and crowd reports offline.",
            ReadinessCheck.summaryPhrase(three)
        )
        assertEquals("${com.sentinelr8.Edition.CROWD_PLUGIN} not installed", three.missing.first { it.part == ReadinessPart.CROWD }.problem)
    }

    @Test
    fun scannerAndLocationProblemsAreSpecific() {
        assertEquals("Location is off", ReadinessCheck.evaluate(state(locationOn = false), now).parts.first().problem)
        assertEquals("Bluetooth scan off", ReadinessCheck.evaluate(state(ble = false), now).parts.first().problem)
        assertEquals("Wi-Fi scan off", ReadinessCheck.evaluate(state(wifi = false), now).parts.first().problem)
        val lost = state().copy(locationTimestampMs = now - 60_000L)
        assertEquals("signal lost", ReadinessCheck.evaluate(lost, now).parts.first { it.part == ReadinessPart.GPS }.problem)
    }

    @Test
    fun audioSilencedIsReported() {
        assertTrue(ReadinessCheck.evaluate(state(settings = SentinelSettings(masterMuted = true)), now).audioSilenced)
        assertTrue(ReadinessCheck.evaluate(state(settings = SentinelSettings(audioMode = AudioMode.VISUAL_ONLY)), now).audioSilenced)
        assertFalse(ReadinessCheck.evaluate(state(), now).audioSilenced)
    }

    // ------------------------------------------------------------------ announcer

    private class Speaker(var answer: StatusSpeech = StatusSpeech.SPOKEN) {
        val said = mutableListOf<String>()
        val asked = mutableListOf<String>()
        fun speak(p: String): StatusSpeech {
            asked += p
            if (answer == StatusSpeech.SPOKEN) said += p
            return answer
        }
    }

    private fun AnnouncerRun.tick(atMs: Long, s: SentinelHudState) =
        announcer.onTick(ReadinessCheck.evaluate(s, atMs), atMs, speaker::speak)

    private class AnnouncerRun(val announcer: ReadinessAnnouncer = ReadinessAnnouncer(), val speaker: Speaker = Speaker())

    /** Readiness for a state as seen at [atMs] (GPS fix one second old at that time). */
    private fun at(atMs: Long, gps: Boolean = true, r8: String = "Live") =
        state(gps = false, r8Status = r8).copy(locationTimestampMs = if (gps) atMs - 1_000L else null)

    @Test
    fun saysReadyAsSoonAsEverythingIsUpButNotBeforeTheEarlyMark() {
        val run = AnnouncerRun()
        run.announcer.onScanStarted(0L)
        run.tick(1_000L, at(1_000L))
        assertTrue("Too early, even though all is up", run.speaker.said.isEmpty())
        run.tick(3_000L, at(3_000L))
        assertEquals(listOf("${Edition.SHORT_NAME} ready. All systems online."), run.speaker.said)
        for (t in 4_000L..60_000L step 1_000L) run.tick(t, at(t))
        assertEquals("Said once", 1, run.speaker.said.size)
    }

    @Test
    fun saysWhatIsMissingAtTheSettleMarkThenAnnouncesEachPartOnceItIsStable() {
        val run = AnnouncerRun()
        run.announcer.onScanStarted(0L)
        for (t in 1_000L..9_000L step 1_000L) run.tick(t, at(t, gps = false, r8 = "Connecting"))
        assertTrue(run.speaker.said.isEmpty())
        run.tick(10_000L, at(10_000L, gps = false, r8 = "Connecting"))
        assertEquals("${Edition.SHORT_NAME} armed, but no GPS yet and R8 not connected.", run.speaker.said.single())

        // GPS flickers on for one tick: not yet.
        run.tick(15_000L, at(15_000L, gps = true, r8 = "Connecting"))
        run.tick(16_000L, at(16_000L, gps = false, r8 = "Connecting"))
        // Then both come up and stay up.
        for (t in 20_000L..22_000L step 1_000L) run.tick(t, at(t, gps = true, r8 = "Live"))
        assertEquals(1, run.speaker.said.size)
        run.tick(23_000L, at(23_000L, gps = true, r8 = "Live"))
        assertEquals("GPS locked and R8 connected.", run.speaker.said.last())
        for (t in 24_000L..120_000L step 1_000L) run.tick(t, at(t, gps = true, r8 = "Live"))
        assertEquals("Nothing more to say", 2, run.speaker.said.size)
    }

    @Test
    fun aPartThatComesUpAfterTheFollowUpWindowIsNotAnnounced() {
        val run = AnnouncerRun(ReadinessAnnouncer(followUpWindowMs = 60_000L))
        run.announcer.onScanStarted(0L)
        for (t in 1_000L..61_000L step 1_000L) run.tick(t, at(t, gps = false))
        for (t in 62_000L..70_000L step 1_000L) run.tick(t, at(t, gps = true))
        assertEquals(1, run.speaker.said.size)
    }

    @Test
    fun aBusyLineWaitsForTheAlertToFinishAndIsDroppedIfItTakesTooLong() {
        val speaker = Speaker(StatusSpeech.BUSY)
        val run = AnnouncerRun(ReadinessAnnouncer(retryMs = 5_000L), speaker)
        run.announcer.onScanStarted(0L)
        run.tick(3_000L, at(3_000L))
        run.tick(4_000L, at(4_000L))
        speaker.answer = StatusSpeech.SPOKEN
        run.tick(5_000L, at(5_000L))
        assertEquals(listOf("${Edition.SHORT_NAME} ready. All systems online."), speaker.said)

        val slow = Speaker(StatusSpeech.BUSY)
        val run2 = AnnouncerRun(ReadinessAnnouncer(retryMs = 5_000L), slow)
        run2.announcer.onScanStarted(0L)
        for (t in 3_000L..8_000L step 1_000L) run2.tick(t, at(t))
        slow.answer = StatusSpeech.SPOKEN
        run2.tick(9_000L, at(9_000L))
        assertTrue("Dropped after the retry window", slow.said.isEmpty())
    }

    @Test
    fun silencedAudioDropsTheLineWithoutRetrying() {
        val speaker = Speaker(StatusSpeech.SILENCED)
        val run = AnnouncerRun(speaker = speaker)
        run.announcer.onScanStarted(0L)
        for (t in 3_000L..10_000L step 1_000L) run.tick(t, at(t))
        assertEquals("Asked once, then let go", 1, speaker.asked.size)
    }

    @Test
    fun nothingIsSaidBeforeStartOrAfterReset() {
        val run = AnnouncerRun()
        run.tick(5_000L, at(5_000L))
        run.announcer.onScanStarted(0L)
        run.announcer.reset()
        for (t in 3_000L..20_000L step 1_000L) run.tick(t, at(t))
        assertTrue(run.speaker.said.isEmpty())
    }

    @Test
    fun aRestartedScanSpeaksAgain() {
        val run = AnnouncerRun()
        run.announcer.onScanStarted(0L)
        run.tick(3_000L, at(3_000L))
        run.announcer.onScanStarted(100_000L)
        run.tick(103_000L, at(103_000L))
        assertEquals(2, run.speaker.said.size)
    }
}
