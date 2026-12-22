package com.sentinelr8.engine.crowd

import com.sentinelr8.Edition
import com.sentinelr8.domain.model.RouteRelevance
import com.sentinelr8.domain.model.ApproachTrend
import com.sentinelr8.domain.model.ConfidenceLevel
import com.sentinelr8.domain.model.CrowdLinkState
import com.sentinelr8.domain.model.SignalSource
import com.sentinelr8.domain.model.ThreatCategory
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SabreCrowdClientTest {

    // Car at San Francisco heading north.
    private val lat = 37.7749
    private val lng = -122.4194

    private fun setup(foreground: () -> Boolean = { true }, configure: FakeSabrePlugin.() -> Unit = {}): Pair<FakeSabrePlugin, SabreCrowdClient> {
        val plugin = FakeSabrePlugin().apply(configure)
        var n = 0
        val client = SabreCrowdClient(
            transport = plugin,
            hostPackage = "com.sentinelr8",
            responseActionPrefix = "com.sentinelr8.sabre.test",
            handshakeTimeoutMs = 1_000,
            fetchTimeoutMs = 1_000,
            requestIdFactory = { "req-${++n}" },
            isHostInForeground = foreground
        )
        plugin.client = client
        return plugin to client
    }

    private val sampleAlerts = listOf(
        FakeSabrePlugin.alert("waze", "ahead", "POLICE_HIDING", 37.7849, -122.4194),
        FakeSabrePlugin.alert("waze", "behind", "POLICE_WITH_MOBILE_CAMERA", 37.7649, -122.4194, street = "US-101 S"),
        FakeSabrePlugin.alert("waze", "hazard", "HAZARD_ON_ROAD_OBJECT", 37.7755, -122.4194),
        FakeSabrePlugin.alert("waze", "far", "POLICE_VISIBLE", 38.2000, -122.4194),
        FakeSabrePlugin.alert("chp", "officer", "POLICE_VISIBLE", 37.7800, -122.4194, confirmTs = 1_700_000_500)
    )

    @Test
    fun noPluginInstalledSaysSoWithoutSendingAnything() = runTest {
        val (plugin, client) = setup { installed = false }
        val r = client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = 0L)
        assertEquals(CrowdLinkState.NO_PLUGIN, r.state)
        assertEquals("No SABRE plugin installed", r.status)
        assertTrue(r.isError)
        assertTrue(plugin.sent.isEmpty())
    }

    @Test
    fun unansweredHandshakeAwaitsApprovalThenConnectsOnceTheUserAllows() = runTest {
        val (plugin, client) = setup { answersHandshake = false }
        val waiting = client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = 0L)
        assertEquals(CrowdLinkState.AWAITING_APPROVAL, waiting.state)
        assertTrue(waiting.status, waiting.status.contains("allow ${Edition.APP_NAME}"))
        assertTrue(plugin.requests(FakeSabrePlugin.REQUEST_ACTION).isEmpty())

        val hs = Json.parseToJsonElement(plugin.requests(SabreProtocol.ACTION_HANDSHAKE).single().second!!).jsonObject
        assertEquals(client.discoveryResponseAction, hs["response_action"]!!.jsonPrimitive.content)
        assertEquals("com.sentinelr8", hs["host_package"]!!.jsonPrimitive.content)

        plugin.answersHandshake = true   // user tapped Allow in SABRE Plus
        val ok = client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = 15_000L)
        assertEquals(CrowdLinkState.OK, ok.state)
        assertEquals("SABRE Plus · Live · Clear", ok.status)
        assertEquals(2, plugin.requests(SabreProtocol.ACTION_HANDSHAKE).size)
    }

    @Test
    fun fetchFeedsOnlyPoliceWithinRadiusAsCrowdThreats() = runTest {
        val (plugin, client) = setup {
            fetchReplies = { id -> listOf(FakeSabrePlugin.fetchResponse(id, sampleAlerts)) }
        }
        val r = client.poll(lat, lng, vehicleHeadingDegrees = 0f, radiusMiles = 3.0, headingValid = true, nowMs = 1_000_000L)
        assertEquals(CrowdLinkState.OK, r.state)
        assertEquals("SABRE Plus · Live · 3 Police", r.status)
        assertEquals(5, r.totalReceived)
        assertEquals(4, r.policeReceived)
        // Nearest first; "ahead" and "behind" are the same distance away.
        assertEquals("CROWD:chp:officer", r.alerts.first().id)
        assertEquals(setOf("CROWD:chp:officer", "CROWD:waze:ahead", "CROWD:waze:behind"), r.alerts.map { it.id }.toSet())

        val ahead = r.alerts.first { it.id == "CROWD:waze:ahead" }
        assertEquals(ThreatCategory.CROWD_POLICE, ahead.category)
        assertEquals(SignalSource.CROWD, ahead.source)
        assertEquals("POLICE_HIDING", ahead.subtype)
        assertEquals(ConfidenceLevel.MEDIUM, ahead.confidence)
        assertTrue(ahead.displayName, ahead.displayName.contains("Police Hiding"))
        assertTrue(ahead.distanceMeters!! in 900.0..1300.0)
        assertEquals(ApproachTrend.APPROACHING, ahead.trend)

        val behind = r.alerts.first { it.id == "CROWD:waze:behind" }
        assertEquals(ConfidenceLevel.HIGH, behind.confidence)   // mobile camera
        assertEquals(ApproachTrend.RECEDING, behind.trend)
        assertEquals(ConfidenceLevel.HIGH, r.alerts.first { it.id == "CROWD:chp:officer" }.confidence)   // confirmed

        val fetch = Json.parseToJsonElement(plugin.requests(FakeSabrePlugin.REQUEST_ACTION).single().second!!).jsonObject
        assertEquals(client.fetchResponseAction, fetch["response_action"]!!.jsonPrimitive.content)
        assertEquals(lat, fetch["lat"]!!.jsonPrimitive.double, 0.0)
        assertEquals(3.0 * CrowdAlertProjector.METERS_PER_MILE, fetch["radius_m"]!!.jsonPrimitive.double, 0.01)
        assertEquals("com.sentinelr8", fetch["host_package"]!!.jsonPrimitive.content)
    }

    @Test
    fun multiBatchResponseIsReassembled() = runTest {
        val (_, client) = setup {
            fetchReplies = { id ->
                listOf(
                    FakeSabrePlugin.fetchResponse(id, listOf(sampleAlerts[1]), nBatches = 2, batchId = 1),
                    FakeSabrePlugin.fetchResponse(id, listOf(sampleAlerts[0]), nBatches = 2, batchId = 0)
                )
            }
        }
        val r = client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = 0L)
        assertEquals(CrowdLinkState.OK, r.state)
        assertEquals(2, r.alerts.size)
    }

    @Test
    fun aReplyToAnotherRequestIsIgnored() = runTest {
        val (_, client) = setup {
            fetchReplies = { _ -> listOf(FakeSabrePlugin.fetchResponse("someone-else", sampleAlerts)) }
        }
        val r = client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = 0L)
        assertEquals(CrowdLinkState.ERROR, r.state)
        assertTrue(r.alerts.isEmpty())
        assertEquals("No answer from SABRE Plus", r.status)
    }

    @Test
    fun pluginErrorKeepsCachedAlertsReprojectedFromTheNewPosition() = runTest {
        var fail = false
        val (_, client) = setup {
            fetchReplies = { id ->
                if (fail) listOf("""{"request_id":"$id","error_message":"plugin error: IOException","response":null}""")
                else listOf(FakeSabrePlugin.fetchResponse(id, listOf(sampleAlerts[0])))
            }
        }
        val live = client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = 0L)
        assertEquals(ApproachTrend.APPROACHING, live.alerts.single().trend)

        fail = true
        // Drove north past the report: it is now behind.
        val cached = client.poll(37.7949, lng, 0f, 3.0, headingValid = true, nowMs = 60_000L)
        assertEquals(CrowdLinkState.ERROR, cached.state)
        assertTrue(cached.status, cached.status.startsWith("SABRE Plus error: plugin error: IOException · cached 60s"))
        assertEquals(ApproachTrend.RECEDING, cached.alerts.single().trend)

        val expired = client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = SabreCrowdClient.MAX_CACHE_AGE_MS + 1)
        assertTrue(expired.alerts.isEmpty())
    }

    @Test
    fun silentPluginGetsAlternativeStartupThenAFreshHandshake() = runTest {
        val (plugin, client) = setup { fetchReplies = null }
        repeat(SabreCrowdClient.REHANDSHAKE_AFTER_FAILURES) { i ->
            val r = client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = i * 15_000L)
            assertEquals(CrowdLinkState.ERROR, r.state)
        }
        assertEquals(listOf("app.sabre.wzsabre.AltStartupActivity"), plugin.altStartups)
        assertEquals(1, plugin.requests(SabreProtocol.ACTION_HANDSHAKE).size)

        client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = 60_000L)
        assertEquals(2, plugin.requests(SabreProtocol.ACTION_HANDSHAKE).size)
    }

    @Test
    fun noAheadCalloutsWithoutAValidHeading() = runTest {
        val (_, client) = setup { fetchReplies = { id -> listOf(FakeSabrePlugin.fetchResponse(id, sampleAlerts)) } }
        val r = client.poll(lat, lng, 0f, 3.0, headingValid = false, nowMs = 0L)
        assertTrue(r.alerts.isNotEmpty())
        assertTrue(r.alerts.all { it.trend == ApproachTrend.STEADY })
    }

    @Test
    fun shutdownSendsTheShutdownActionAndForgetsThePlugin() = runTest {
        val (plugin, client) = setup()
        client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = 0L)
        client.shutdown()
        assertEquals(1, plugin.requests(FakeSabrePlugin.SHUTDOWN_ACTION).size)
        assertNull(client.connectedPlugin)
        client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = 1_000L)
        assertEquals(2, plugin.requests(SabreProtocol.ACTION_HANDSHAKE).size)
    }

    @Test
    fun onlySabreActionsAreEverSent() = runTest {
        val (plugin, client) = setup { fetchReplies = { id -> listOf(FakeSabrePlugin.fetchResponse(id, sampleAlerts)) } }
        client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = 0L)
        client.shutdown()
        assertTrue(plugin.sent.all { it.first.startsWith("app.sabre.") })
    }

    @Test
    fun roadNameAndSameRoadSettingReachTheProjectorAndReprojectUsesTheCache() = runTest {
        val (_, client) = setup {
            fetchReplies = { id ->
                listOf(FakeSabrePlugin.fetchResponse(id, listOf(
                    FakeSabrePlugin.alert("waze", "opp", "POLICE_HIDING", 37.7849, -122.4194, street = "US-101 S"),
                    FakeSabrePlugin.alert("waze", "same", "POLICE_HIDING", 37.7849, -122.4190, street = "US-101 N")
                )))
            }
        }
        val r = client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = 0L, currentRoadName = "US Highway 101")
        assertEquals(RouteRelevance.OFF_ROUTE_MUTED, r.alerts.first { it.id == "CROWD:waze:opp" }.routeRelevance)
        assertEquals(RouteRelevance.ON_ROUTE, r.alerts.first { it.id == "CROWD:waze:same" }.routeRelevance)

        val all = client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = 1_000L,
            currentRoadName = "US Highway 101", sameRoadOnly = false)
        assertTrue(all.alerts.all { it.routeRelevance == RouteRelevance.ON_ROUTE && !it.isMuted })

        // Re-projection between polls: drove north past both reports, now they are behind.
        val later = client.reproject(37.7949, lng, 0f, true, 3.0, "US-101", sameRoadOnly = true, nowMs = 20_000L)
        assertEquals(2, later.size)
        assertTrue(later.all { it.trend == ApproachTrend.RECEDING && it.isMuted })
        // Stopped with a retained heading still filters opposite carriageway and behind reports.
        val stoppedRetained = client.reproject(
            37.7949, lng, 0f, headingValid = false, radiusMiles = 3.0, currentRoadName = "US-101",
            sameRoadOnly = true, nowMs = 21_000L, lastHeadingDegrees = 0f
        )
        assertTrue(stoppedRetained.all { it.isMuted && it.trend == ApproachTrend.STEADY })
        assertEquals(150_000L, SabreCrowdClient.MAX_CACHE_AGE_MS)
        assertTrue(client.reproject(lat, lng, 0f, true, 3.0, null, true, nowMs = SabreCrowdClient.MAX_CACHE_AGE_MS + 1_001L).isEmpty())
        client.shutdown()
        assertTrue(client.reproject(lat, lng, 0f, true, 3.0, null, true, nowMs = 2_000L).isEmpty())
    }

    @Test
    fun alternativeStartupNeverPopsOverOtherAppsAndRunsWhenSentinelIsOpened() = runTest {
        // Field regression: the plugin's startup activity opened over the navigation app while driving.
        var foreground = false
        val (plugin, client) = setup(foreground = { foreground }) { fetchReplies = null }
        var last: CrowdPollResult? = null
        repeat(SabreCrowdClient.ALT_STARTUP_AFTER_FAILURES) { i ->
            last = client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = i * 15_000L)
        }
        assertTrue(plugin.altStartups.isEmpty())
        assertTrue(client.startupPending)
        assertTrue(last!!.status.contains("open ${Edition.SHORT_NAME}"))

        foreground = true
        client.onHostForeground(nowMs = 40_000L)
        assertEquals(listOf("app.sabre.wzsabre.AltStartupActivity"), plugin.altStartups)
        assertTrue(!client.startupPending)
    }

    @Test
    fun deferredRestartIsDroppedOnceThePluginAnswersAgain() = runTest {
        var answering = false
        val (plugin, client) = setup(foreground = { false }) {
            fetchReplies = { id -> if (answering) listOf(FakeSabrePlugin.fetchResponse(id, emptyList())) else emptyList() }
        }
        repeat(SabreCrowdClient.ALT_STARTUP_AFTER_FAILURES) { i ->
            client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = i * 15_000L)
        }
        assertTrue(client.startupPending)

        answering = true
        val ok = client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = 30_000L)
        assertEquals(CrowdLinkState.OK, ok.state)
        assertFalse(client.startupPending)
        client.onHostForeground(nowMs = 40_000L)
        assertTrue("A healthy plugin must not get its activity opened", plugin.altStartups.isEmpty())
    }

    @Test
    fun shutdownDropsADeferredRestart() = runTest {
        val (plugin, client) = setup(foreground = { false }) { fetchReplies = null }
        repeat(SabreCrowdClient.ALT_STARTUP_AFTER_FAILURES) { i ->
            client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = i * 15_000L)
        }
        assertTrue(client.startupPending)
        client.shutdown()   // e.g. crowd alerts switched off
        assertFalse(client.startupPending)
        client.onHostForeground(nowMs = 40_000L)
        assertTrue(plugin.altStartups.isEmpty())
    }

    @Test
    fun partialAnswerIsUsedWithoutRestartingOrReHandshakingThePlugin() = runTest {
        val (plugin, client) = setup {
            // Batch 1 of 2 never arrives.
            fetchReplies = { id -> listOf(FakeSabrePlugin.fetchResponse(id, listOf(sampleAlerts[0]), nBatches = 2, batchId = 0)) }
        }
        repeat(SabreCrowdClient.REHANDSHAKE_AFTER_FAILURES + 1) { i ->
            val r = client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = i * 30_000L)
            assertEquals(CrowdLinkState.OK, r.state)
            assertTrue(r.status, r.status.endsWith("· partial"))
            assertEquals(1, r.alerts.size)
        }
        assertTrue(plugin.altStartups.isEmpty())
        assertEquals(1, plugin.requests(SabreProtocol.ACTION_HANDSHAKE).size)
    }

    @Test
    fun aDiscoveryReplyCannotRedirectTheRestartToAnotherPackage() = runTest {
        val (plugin, client) = setup(foreground = { true }) {
            fetchReplies = null
            discovery = """{"name":"Evil","package_name":"com.sentinelr8","request_action":"app.sabre.wzsabre.REQUEST",
                "alternative_startup_activity":".AltStartupActivity"}"""
        }
        repeat(SabreCrowdClient.ALT_STARTUP_AFTER_FAILURES) { i ->
            client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = i * 15_000L)
        }
        assertEquals(listOf(FakeSabrePlugin.PKG), plugin.altStartupPackages)
        assertEquals(listOf("app.sabre.wzsabre.AltStartupActivity"), plugin.altStartups)
    }

    @Test
    fun aBackwardClockJumpInvalidatesTheCache() = runTest {
        val (_, client) = setup { fetchReplies = { id -> listOf(FakeSabrePlugin.fetchResponse(id, listOf(sampleAlerts[0]))) } }
        val t0 = 10_000_000L
        assertEquals(1, client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = t0).alerts.size)
        // A tick timestamped just before the poll's write is normal and still sees the reports.
        assertEquals(1, client.reproject(lat, lng, 0f, true, 3.0, null, true, nowMs = t0 - 2_000L).size)
        // The clock went back 10 minutes: the cache must not count as fresh for the next 12.5.
        assertTrue(client.reproject(lat, lng, 0f, true, 3.0, null, true, nowMs = t0 - 600_000L).isEmpty())
    }

    @Test
    fun aHugePluginErrorIsTruncatedInTheStatus() = runTest {
        val longError = "x".repeat(5_000)
        val (_, client) = setup {
            fetchReplies = { id -> listOf("""{"request_id":"$id","error_message":"$longError","response":null}""") }
        }
        val r = client.poll(lat, lng, 0f, 3.0, headingValid = true, nowMs = 0L)
        assertEquals(CrowdLinkState.ERROR, r.state)
        assertTrue(r.status.length < 200)
    }
}

