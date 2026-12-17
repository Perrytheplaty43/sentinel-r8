package com.sentinelr8.engine.crowd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Dec 16 2026 probe: Waze answered every request with HTTP 403. */
class WazeBlockedTest {

    @Test
    fun http403IsBlockedNotRateLimitedAndPausesPolling() {
        var calls = 0
        val client = WazeCrowdClient(fetcher = {
            calls++
            WazeCrowdClient.FetchResponse(code = 403, body = "<!doctype html><title>403</title>403 Forbidden")
        })
        val r1 = client.pollPoliceAlerts(37.775, -122.419, 180f, 3.0, nowMs = 0L)
        assertTrue(r1.isBlocked)
        assertTrue(r1.isError)
        assertTrue(r1.status, r1.status.startsWith(WazeCrowdClient.BLOCKED_STATUS))
        assertTrue(r1.alerts.isEmpty())
        assertEquals(1, calls)

        // No request for the whole pause.
        val r2 = client.pollPoliceAlerts(37.775, -122.419, 180f, 3.0, nowMs = 20 * 60_000L)
        assertTrue(r2.isBlocked)
        assertTrue(r2.status, r2.status.contains("retry in"))
        assertEquals(1, calls)

        // After the pause it tries once more.
        client.pollPoliceAlerts(37.775, -122.419, 180f, 3.0, nowMs = WazeCrowdClient.BLOCKED_PAUSE_MS + 1L)
        assertEquals(2, calls)
    }

    @Test
    fun resetBackoffClearsTheBlockAndASuccessClearsTheFlag() {
        var code = 403
        val client = WazeCrowdClient(fetcher = { WazeCrowdClient.FetchResponse(code = code, body = """{"alerts":[]}""") })
        assertTrue(client.pollPoliceAlerts(47.0, -122.0, 0f, 3.0, nowMs = 0L).isBlocked)
        code = 200
        client.resetBackoff()
        val ok = client.pollPoliceAlerts(47.0, -122.0, 0f, 3.0, nowMs = 1_000L)
        assertFalse(ok.isBlocked)
        assertFalse(ok.isError)
        assertEquals("Live · Clear", ok.status)
    }

    @Test
    fun http429IsStillARateLimit() {
        val client = WazeCrowdClient(fetcher = { WazeCrowdClient.FetchResponse(code = 429, body = null) })
        val r = client.pollPoliceAlerts(47.0, -122.0, 0f, 3.0, nowMs = 0L)
        assertFalse(r.isBlocked)
        assertTrue(r.status, r.status.startsWith("Rate-limited"))
    }
}
