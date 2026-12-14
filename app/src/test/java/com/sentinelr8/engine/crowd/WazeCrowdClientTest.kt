package com.sentinelr8.engine.crowd

import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class WazeCrowdClientTest {

    private val sampleGeoRssJson = """
        {
          "alerts": [
            {
              "uuid": "police-001",
              "type": "POLICE",
              "subtype": "POLICE_HIDING",
              "street": "I-280 N",
              "reliability": 8,
              "pubMillis": 1700000000000,
              "location": { "x": -122.4194, "y": 37.7849 }
            },
            {
              "uuid": "police-002",
              "type": "POLICE",
              "subtype": "POLICE_WITH_MOBILE_CAMERA",
              "street": "US-101 S",
              "reliability": 6,
              "pubMillis": 1700000005000,
              "location": { "x": -122.4194, "y": 37.7649 }
            },
            {
              "uuid": "jam-003",
              "type": "JAM",
              "subtype": "JAM_HEAVY_TRAFFIC",
              "street": "Market St",
              "reliability": 10,
              "location": { "x": -122.4194, "y": 37.7755 }
            },
            {
              "uuid": "police-far",
              "type": "POLICE",
              "subtype": "POLICE_VISIBLE",
              "street": "Far Away Hwy",
              "reliability": 9,
              "location": { "x": -122.4194, "y": 38.2000 }
            }
          ]
        }
    """.trimIndent()

    @Test
    fun parsesOnlyPoliceAlertsWithinRadiusAndComputesDistanceAndBearing() {
        val client = WazeCrowdClient {
            WazeCrowdClient.FetchResponse(code = 200, body = sampleGeoRssJson)
        }

        // User heading North (0 deg) at (37.7749, -122.4194)
        val result = client.pollPoliceAlerts(
            latitude = 37.7749,
            longitude = -122.4194,
            vehicleHeadingDegrees = 0f,
            radiusMiles = 3.0,
            nowMs = 1_000_000L
        )

        assertFalse(result.isError)
        assertEquals(2, result.alerts.size)

        val ahead = result.alerts.first { it.id == "WAZE:police-001" }
        assertEquals(ThreatCategory.CROWD_POLICE, ahead.category)
        assertEquals(SignalSource.WAZE, ahead.source)
        assertEquals("POLICE_HIDING", ahead.subtype)
        assertEquals(ConfidenceLevel.HIGH, ahead.confidence)
        assertTrue(ahead.displayName.contains("Police Hiding"))
        assertTrue(ahead.displayName.contains("I-280 N"))
        assertNotNull(ahead.distanceMeters)
        // ~0.01 deg lat is ~1111 meters
        assertTrue(ahead.distanceMeters!! in 900.0..1300.0)
        // Bearing directly north (~0 deg) with vehicle heading 0 deg -> APPROACHING
        assertEquals(ApproachTrend.APPROACHING, ahead.trend)

        val behind = result.alerts.first { it.id == "WAZE:police-002" }
        assertEquals("POLICE_WITH_MOBILE_CAMERA", behind.subtype)
        assertEquals(ConfidenceLevel.HIGH, behind.confidence)
        // Directly south (~180 deg) with vehicle heading 0 deg -> RECEDING
        assertEquals(ApproachTrend.RECEDING, behind.trend)
    }

    @Test
    fun handlesRateLimitingAndNetworkErrorsGracefullyWithBackoff() {
        var callCount = 0
        val rateLimitedClient = WazeCrowdClient {
            callCount++
            WazeCrowdClient.FetchResponse(code = 429, body = null)
        }

        val r1 = rateLimitedClient.pollPoliceAlerts(37.77, -122.41, 0f, 3.0, nowMs = 10_000L)
        assertTrue(r1.isError)
        assertTrue(r1.alerts.isEmpty())
        assertEquals(1, callCount)

        // Second call within backoff window should NOT invoke fetcher
        val r2 = rateLimitedClient.pollPoliceAlerts(37.77, -122.41, 0f, 3.0, nowMs = 20_000L)
        assertEquals(1, callCount)
        assertTrue(r2.status.startsWith("Backoff"))

        val offlineClient = WazeCrowdClient {
            throw IOException("Network unreachable")
        }
        val r3 = offlineClient.pollPoliceAlerts(37.77, -122.41, 0f, 3.0, nowMs = 10_000L)
        assertTrue(r3.isError)
        assertEquals("Offline", r3.status)
        assertTrue(r3.alerts.isEmpty())
    }

    @Test
    fun buildsValidGeoRssBoundingBoxUrl() {
        val client = WazeCrowdClient { WazeCrowdClient.FetchResponse(200, "{}") }
        val url = client.buildGeoRssUrl(37.7749, -122.4194, 3.0)
        assertTrue(url.startsWith("https://www.waze.com/live-map/api/georss?"))
        assertTrue(url.contains("env=na"))
        assertTrue(url.contains("types=alerts"))
        assertTrue(url.contains("top="))
        assertTrue(url.contains("bottom="))
        assertTrue(url.contains("left="))
        assertTrue(url.contains("right="))
    }
}
