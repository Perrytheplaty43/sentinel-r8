package com.sentinelr8.engine.crowd

import com.sentinelr8.domain.model.ApproachTrend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class WazeCacheAndParsingTest {

    private val body = """
        {"alerts":[
          {"uuid":"a","type":"POLICE","reliability":8,"location":{"x":-122.0,"y":37.01}},
          {"uuid":"a","type":"POLICE","reliability":8,"location":{"x":-122.0,"y":37.01}},
          {"uuid":"b","type":"POLICEMAN","reliability":6,"location":{"x":-122.0,"y":36.99}},
          {"uuid":"bad","type":"POLICE","location":{"x":"oops","y":null}},
          {"uuid":"c","type":"POLICE","location":{"x":-122.0,"y":123.0}},
          "not-an-object"
        ]}
    """.trimIndent()

    @Test
    fun malformedElementsAreSkippedDuplicatesMergedAndPolicemanAccepted() {
        val raw = WazeCrowdClient { WazeCrowdClient.FetchResponse(200, body) }.parseRawAlerts(body)
        assertEquals(listOf("a", "b"), raw.map { it.uuid })
    }

    @Test
    fun cachedAlertsAreReprojectedFromTheCurrentPositionWhileOffline() {
        var online = true
        val client = WazeCrowdClient {
            if (online) WazeCrowdClient.FetchResponse(200, body) else throw IOException("no signal")
        }
        val live = client.pollPoliceAlerts(37.0, -122.0, vehicleHeadingDegrees = 0f, radiusMiles = 3.0, nowMs = 0L)
        assertEquals(2, live.alerts.size)
        assertEquals(ApproachTrend.APPROACHING, live.alerts.first { it.id == "WAZE:a" }.trend)

        online = false
        // Car drove north past alert "a": it is now behind, and distances are recomputed.
        val cached = client.pollPoliceAlerts(37.02, -122.0, vehicleHeadingDegrees = 0f, radiusMiles = 3.0, nowMs = 60_000L)
        assertTrue(cached.status, cached.status.startsWith("Offline · cached 60s"))
        val a = cached.alerts.first { it.id == "WAZE:a" }
        assertEquals(ApproachTrend.RECEDING, a.trend)
        assertEquals(1_112.0, a.distanceMeters!!, 15.0)
    }

    @Test
    fun cacheExpiresAfterFiveMinutes() {
        var online = true
        val client = WazeCrowdClient {
            if (online) WazeCrowdClient.FetchResponse(200, body) else throw IOException("no signal")
        }
        client.pollPoliceAlerts(37.0, -122.0, 0f, 3.0, nowMs = 0L)
        online = false
        client.resetBackoff()
        val stale = client.pollPoliceAlerts(37.0, -122.0, 0f, 3.0, nowMs = WazeCrowdClient.MAX_CACHE_AGE_MS + 1)
        assertTrue(stale.alerts.isEmpty())
        assertEquals("Offline", stale.status)
    }

    @Test
    fun noAheadCalloutsWithoutAValidHeading() {
        val client = WazeCrowdClient { WazeCrowdClient.FetchResponse(200, body) }
        val result = client.pollPoliceAlerts(37.0, -122.0, 0f, 3.0, nowMs = 0L, headingValid = false)
        assertTrue(result.alerts.all { it.trend == ApproachTrend.STEADY })
    }
}
