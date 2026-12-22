package com.sentinelr8.engine.aircraft

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class AdsbAircraftClientTest {

    /**
     * Trimmed from a live `GET https://api.adsb.lol/v2/point/47.61/-122.33/25` (HTTP 200, Dec 16 2026),
     * plus one catalog airframe. Note: `track` is absent on many aircraft (true_heading instead),
     * `alt_baro` is the string "ground" on the ramp, and `desc` / `ownOp` are not returned.
     */
    private val liveJson = """
        {"ac":[
        {"hex":"ab3b8b","type":"adsb_icao","flight":"AMF1972 ","r":"N8226Z","t":"BE99","alt_baro":2425,"alt_geom":2425,"gs":135.1,"track":213.22,"squawk":"4735","category":"A6","lat":47.602844,"lon":-122.656723,"seen_pos":0.248,"seen":0.2,"rssi":-17.6,"dst":13.203,"dir":268.3},
        {"hex":"a744b3","type":"adsb_icao","flight":"ASA493  ","r":"N568AS","t":"B738","alt_baro":1450,"gs":128.0,"true_heading":161.5,"lat":47.5,"lon":-122.31,"seen_pos":0.0,"seen":0.0},
        {"hex":"a5a11a","type":"adsb_icao","flight":"ASA423  ","r":"N462AS","t":"B739","alt_baro":"ground","gs":6.2,"lat":47.44,"lon":-122.30,"seen":0.1},
        {"hex":"896177","type":"adsb_icao","flight":"UAE93Q  ","r":"A6-EWE","t":"B77L","alt_baro":8200,"gs":345.6,"lat":47.7,"lon":-122.2,"seen":0.0},
        {"hex":"ac911d","type":"adsb_icao","flight":"CFS7657 ","r":"N909FE","t":"C208","alt_baro":1200,"gs":120.0,"lat":47.5,"lon":-122.2,"seen":75.0},
        {"hex":"a3323a","type":"adsb_icao","flight":"WSP3    ","r":"N305DK","t":"C206","alt_baro":2000,"gs":95.4,"true_heading":10.0,"squawk":"1200","lat":47.66,"lon":-122.31,"seen_pos":2.0,"seen":0.5},
        {"hex":"ace397","type":"adsb_icao","alt_baro":"ground","gs":0.2,"lat":47.45,"lon":-122.31,"seen":19.2}
        ]
        ,"msg": "No error"
        ,"now": 1797470891500
        ,"total": 7
        ,"ctime": 1797470891500
        ,"ptime": 0
        }
    """.trimIndent()

    private val catalog = PoliceAircraftCatalog.parse(
        sequenceOf("hex,registration,type,operator,tag", "A3323A,N305DK,C206,Washington State Patrol,plane-alert-db")
    )

    private class FakeHttp(private val responder: (String, Map<String, String>) -> AdsbHttpResponse) : AdsbHttp {
        val calls = mutableListOf<Pair<String, Map<String, String>>>()
        override fun get(url: String, headers: Map<String, String>): AdsbHttpResponse {
            calls += url to headers
            return responder(url, headers)
        }
    }

    private fun client(http: AdsbHttp) = AdsbAircraftClient(http = http)

    @Test
    fun parsesLiveFieldNamesIncludingGroundAltitude() {
        val parsed = AdsbJsonParser.parse(liveJson)
        assertEquals(1797470891500L, parsed.serverNowMs)
        assertEquals(7, parsed.aircraft.size)

        val be99 = parsed.aircraft.first { it.hex == "ab3b8b" }
        assertEquals("AMF1972", be99.callsign)
        assertEquals("N8226Z", be99.registration)
        assertEquals("BE99", be99.type)
        assertEquals(2425, be99.altBaroFt)
        assertFalse(be99.onGround)
        assertEquals(135.1, be99.groundSpeedKt!!, 1e-9)
        assertEquals(213.22, be99.trackDeg!!, 1e-9)
        assertEquals(47.602844, be99.lat!!, 1e-9)
        assertEquals("4735", be99.squawk)
        assertEquals(0.2, be99.seenSec!!, 1e-9)
        assertEquals(0.248, be99.seenPosSec!!, 1e-9)

        val ramp = parsed.aircraft.first { it.hex == "a5a11a" }
        assertTrue("\"ground\" is a flag, not a parse failure", ramp.onGround)
        assertNull(ramp.altBaroFt)

        val wsp = parsed.aircraft.first { it.hex == "a3323a" }
        assertEquals("Track falls back to true_heading", 10.0, wsp.trackDeg!!, 1e-9)
        assertNull(wsp.ownOp)
        assertNull(wsp.desc)

        val anon = parsed.aircraft.first { it.hex == "ace397" }
        assertNull(anon.callsign)
        assertNull(anon.type)
    }

    @Test
    fun parsesOptionalOwnerAndDescriptionAndEmptyReplies() {
        val one = AdsbJsonParser.parse(
            """{"ac":[{"hex":"~a1b2c3","flight":"GUARDIAN1","t":"b407","desc":"BELL 407","ownOp":"King County Sheriff","alt_baro":1500.6,"gs":80}],"now":1}"""
        ).aircraft.single()
        assertEquals("King County Sheriff", one.ownOp)
        assertEquals("BELL 407", one.desc)
        assertEquals("B407", one.type)
        assertEquals(1501, one.altBaroFt)

        assertTrue(AdsbJsonParser.parse("""{"ac":[],"msg":"No error","now":1}""").aircraft.isEmpty())
        assertTrue(AdsbJsonParser.parse("""{"ac":null,"msg":"No error","now":1}""").aircraft.isEmpty())
        assertTrue(runCatching { AdsbJsonParser.parse("<html>502</html>") }.isFailure)
        assertTrue(runCatching { AdsbJsonParser.parse("""{"error":"x"}""") }.isFailure)
    }

    @Test
    fun usableFilterDropsGroundHighAndStaleAircraft() {
        val usable = AdsbAircraftClient.filterUsable(AdsbJsonParser.parse(liveJson).aircraft, maxAltitudeFt = 8000)
        val hexes = usable.map { it.hex }.toSet()
        assertEquals(setOf("ab3b8b", "a744b3", "a3323a"), hexes)
        // 8200 ft is above the 8000 ft ceiling, "ground" is on the ramp, seen 75 s is stale.
        assertFalse("896177" in hexes)
        assertFalse("a5a11a" in hexes)
        assertFalse("ac911d" in hexes)
        assertEquals(2, AdsbAircraftClient.filterUsable(AdsbJsonParser.parse(liveJson).aircraft, 2000).size)
    }

    @Test
    fun radiusAndUrl() {
        assertEquals(15, AdsbAircraftClient.radiusNm(15.0))
        assertEquals(5, AdsbAircraftClient.radiusNm(2.0))
        assertEquals(25, AdsbAircraftClient.radiusNm(25.0))
        assertEquals(25, AdsbAircraftClient.radiusNm(40.0))
        assertEquals("NaN never reaches roundToInt", 5, AdsbAircraftClient.radiusNm(Double.NaN))
        assertEquals(25, AdsbAircraftClient.radiusNm(Double.POSITIVE_INFINITY))
        assertEquals(
            "Position rounded to ~1 km before it leaves the phone",
            "https://api.adsb.lol/v2/point/47.61/-122.33/13",
            AdsbAircraftClient.buildUrl("https://api.adsb.lol/", 47.61234, -122.33456, 13)
        )
    }

    @Test
    fun searchCircleCoversTheShownRadiusFromTheRoundedPosition() {
        // Field gap: 15 mi was sent as 13 nm (14.96 mi) around a centre up to ~750 m off, so edge
        // aircraft were missed and those in the projector's slack band were never refreshed.
        for (miles in 5..25) {
            val requestedM = AdsbAircraftClient.radiusNm(miles.toDouble()) * 1852.0
            val neededM = miles * 1609.344 * AircraftProjector.RADIUS_SLACK + 750.0
            assertTrue("$miles mi: $requestedM m < $neededM m", requestedM >= neededM)
        }
    }

    @Test
    fun aReplyWithAnErrorMessageAndNoAircraftIsNotAnEmptySky() {
        assertTrue(runCatching { AdsbJsonParser.parse("""{"msg":"You have exceeded your quota","now":1}""") }.isFailure)
        assertTrue(runCatching { AdsbJsonParser.parse("""{"ac":null,"msg":"rate limited"}""") }.isFailure)
        assertTrue(AdsbJsonParser.parse("""{"msg":"No error","now":1}""").aircraft.isEmpty())

        // ...so it fails over to the other aggregator instead of reporting a clear sky.
        val http = FakeHttp { url, _ ->
            if (url.contains("adsb.lol")) AdsbHttpResponse(200, """{"msg":"quota exceeded"}""") else AdsbHttpResponse(200, liveJson)
        }
        val r = client(http).poll(47.61, -122.33, 15.0, 8000, "", catalog, 0L)
        assertTrue(r.ok)
        assertEquals(AdsbAircraftClient.STATUS_OK_FALLBACK, r.status)
        assertEquals(1, r.matched.size)
    }

    @Test
    fun parkedOrTaxiingAircraftAreDroppedButLowMovingHelicoptersAreKept() {
        // Dec 21 2026: a sheriff helicopter sitting at its base reported 125-175 ft alt_baro with no
        // "ground" flag. Low AND slow is parked / taxiing; low but moving is a real low pass.
        val json = """
            {"ac":[
            {"hex":"a00001","flight":"SHERIFF1","t":"B407","alt_baro":150,"gs":0.4,"lat":47.6,"lon":-122.3,"seen":0.5},
            {"hex":"a00002","flight":"SHERIFF2","t":"B407","alt_baro":125,"gs":29.9,"lat":47.6,"lon":-122.3,"seen":0.5},
            {"hex":"a00003","flight":"GUARDIAN1","t":"B407","alt_baro":175,"gs":45.0,"lat":47.6,"lon":-122.3,"seen":0.5},
            {"hex":"a00004","flight":"GUARDIAN2","t":"B407","alt_baro":200,"gs":5.0,"lat":47.6,"lon":-122.3,"seen":0.5},
            {"hex":"a00005","flight":"GUARDIAN3","t":"B407","alt_baro":150,"lat":47.6,"lon":-122.3,"seen":0.5},
            {"hex":"a00006","flight":"SHERIFF3","t":"B407","alt_baro":-75,"gs":2.0,"lat":47.6,"lon":-122.3,"seen":0.5},
            {"hex":"a00007","flight":"SHERIFF4","t":"B407","alt_baro":"ground","gs":12.0,"lat":47.6,"lon":-122.3,"seen":0.5}
            ],"msg":"No error"}
        """.trimIndent()
        val parsed = AdsbJsonParser.parse(json).aircraft
        val hexes = AdsbAircraftClient.filterUsable(parsed, maxAltitudeFt = 8000).map { it.hex }.toSet()
        assertEquals(
            "Moving low helicopter, one at the 200 ft limit and one with no ground speed are kept",
            setOf("a00003", "a00004", "a00005"), hexes
        )
        assertTrue(AdsbAircraftClient.isParkedOrTaxiing(parsed.first { it.hex == "a00001" }))
        assertTrue(AdsbAircraftClient.isParkedOrTaxiing(parsed.first { it.hex == "a00007" }))
        assertFalse(AdsbAircraftClient.isParkedOrTaxiing(parsed.first { it.hex == "a00003" }))
    }

    @Test
    fun altitudeFallsBackToGeometricAndNonFiniteNumbersAreDropped() {
        val ac = AdsbJsonParser.parse(
            """{"ac":[{"hex":"a1b2c3","alt_geom":2150,"lat":47.6,"lon":-122.3}],"msg":"No error"}"""
        ).aircraft.single()
        assertEquals(2150, ac.altBaroFt)
        assertFalse(ac.onGround)
        val ground = AdsbJsonParser.parse(
            """{"ac":[{"hex":"a1b2c3","alt_baro":"ground","alt_geom":350}],"msg":"No error"}"""
        ).aircraft.single()
        assertTrue(ground.onGround)
        assertNull(ground.altBaroFt)
    }

    @Test
    fun anUnsendableApiKeyIsReportedAndTheFallbackStillAnswers() {
        assertTrue(AdsbAircraftClient.isValidApiKey("abc-123_XYZ"))
        assertFalse(AdsbAircraftClient.isValidApiKey("abc 123"))
        assertFalse(AdsbAircraftClient.isValidApiKey("k\u00e9y"))
        assertFalse(AdsbAircraftClient.isValidApiKey("a\nb"))

        val http = FakeHttp { _, _ -> AdsbHttpResponse(200, liveJson) }
        val r = client(http).poll(47.61, -122.33, 15.0, 8000, "bad key", catalog, 0L)
        assertTrue(r.ok)
        assertEquals(AdsbAircraftClient.STATUS_OK_FALLBACK, r.status)
        assertEquals("The bad key was never put on the wire", 1, http.calls.size)
        assertFalse(http.calls.single().second.containsKey(AdsbAircraftClient.API_KEY_HEADER))

        val primaryOnly = AdsbAircraftClient(http = FakeHttp { _, _ -> AdsbHttpResponse(200, liveJson) }, fallbackBaseUrl = null)
        val bad = primaryOnly.poll(47.61, -122.33, 15.0, 8000, "bad key", catalog, 0L)
        assertFalse(bad.ok)
        assertEquals(AdsbAircraftClient.STATUS_BAD_KEY, bad.status)
    }

    @Test
    fun pollMatchesCatalogAircraftOnlyAndRejectsAirliners() {
        val http = FakeHttp { _, _ -> AdsbHttpResponse(200, liveJson) }
        val now = 1_797_470_891_500L
        val r = client(http).poll(47.61, -122.33, 15.0, 8000, "", catalog, now)
        assertTrue(r.ok)
        assertEquals(AdsbAircraftClient.STATUS_OK, r.status)
        assertEquals(3, r.usableCount)
        val m = r.matched.single()
        assertEquals("a3323a", m.aircraft.hex)
        assertEquals(AircraftMatchKind.HEX_DB, m.match.kind)
        assertEquals("Position time = now - seen_pos", now - 2_000L, m.positionTimeMs)
        assertEquals(AdsbAircraftClient.POLL_INTERVAL_MS, r.nextPollDelayMs)
        assertEquals("https://api.adsb.lol/v2/point/47.61/-122.33/15", http.calls.single().first)
        assertFalse("No key: no header", http.calls.single().second.containsKey(AdsbAircraftClient.API_KEY_HEADER))
    }

    @Test
    fun apiKeyIsSentOnlyToAdsbLol() {
        val http = FakeHttp { url, _ ->
            if (url.contains("adsb.lol")) AdsbHttpResponse(503, "") else AdsbHttpResponse(200, liveJson)
        }
        client(http).poll(47.61, -122.33, 15.0, 8000, " secret-key ", catalog, 0L)
        assertEquals("secret-key", http.calls[0].second[AdsbAircraftClient.API_KEY_HEADER])
        assertTrue(http.calls[1].first.startsWith("https://api.airplanes.live/v2/point/"))
        assertFalse(http.calls[1].second.containsKey(AdsbAircraftClient.API_KEY_HEADER))
    }

    @Test
    fun withoutAFallbackOnlyAdsbLolIsEverAsked() {
        var code = 429
        val http = FakeHttp { _, _ -> AdsbHttpResponse(code, liveJson, retryAfterSec = 120) }
        val c = AdsbAircraftClient(http = http, fallbackBaseUrl = null)
        val limited = c.poll(47.61, -122.33, 15.0, 8000, "", catalog, 0L)
        assertFalse(limited.ok)
        assertEquals(AdsbAircraftClient.STATUS_RATE_LIMITED, limited.status)
        c.poll(47.61, -122.33, 15.0, 8000, "", catalog, 30_000L)
        assertEquals("Waits out Retry-After", 1, http.calls.size)
        code = 200
        assertEquals(AdsbAircraftClient.STATUS_OK, c.poll(47.61, -122.33, 15.0, 8000, "", catalog, 121_000L).status)
        assertTrue(http.calls.all { it.first.startsWith("https://api.adsb.lol/") })
    }

    @Test
    fun rateLimitFallsBackToAirplanesLiveAndBacksOffThePrimary() {
        var primaryCode = 429
        val http = FakeHttp { url, _ ->
            when {
                !url.contains("adsb.lol") -> AdsbHttpResponse(200, liveJson)
                primaryCode == 200 -> AdsbHttpResponse(200, liveJson)
                else -> AdsbHttpResponse(primaryCode, "", retryAfterSec = 120)
            }
        }
        val c = client(http)
        val first = c.poll(47.61, -122.33, 15.0, 8000, "", catalog, 0L)
        assertTrue(first.ok)
        assertEquals(AdsbAircraftClient.STATUS_OK_FALLBACK, first.status)
        assertEquals(1, first.matched.size)
        assertEquals(2, http.calls.size)

        // Within Retry-After: the primary is not hit again.
        primaryCode = 200
        c.poll(47.61, -122.33, 15.0, 8000, "", catalog, 30_000L)
        assertEquals(3, http.calls.size)
        assertTrue(http.calls[2].first.contains("airplanes.live"))

        // After it: back to adsb.lol.
        val back = c.poll(47.61, -122.33, 15.0, 8000, "", catalog, 121_000L)
        assertEquals(AdsbAircraftClient.STATUS_OK, back.status)
        assertTrue(http.calls[3].first.contains("adsb.lol"))
    }

    @Test
    fun bothEndpointsDownReportsStatusAndBacksOffCleanly() {
        val http = FakeHttp { url, _ ->
            if (url.contains("adsb.lol")) AdsbHttpResponse(429, "", retryAfterSec = 300) else AdsbHttpResponse(502, "")
        }
        val c = client(http)
        val r = c.poll(47.61, -122.33, 15.0, 8000, "", catalog, 0L)
        assertFalse(r.ok)
        assertTrue(r.matched.isEmpty())
        assertEquals("Last failure wins", "ADS-B 502", r.status)
        assertEquals("Fallback backs off 60 s on its first failure", 60_000L, r.nextPollDelayMs)

        // While both are backed off nothing is sent.
        val idle = c.poll(47.61, -122.33, 15.0, 8000, "", catalog, 10_000L)
        assertEquals(AdsbAircraftClient.STATUS_RATE_LIMITED, idle.status)
        assertEquals(2, http.calls.size)
        assertTrue(idle.nextPollDelayMs in AdsbAircraftClient.MIN_RETRY_MS..AdsbAircraftClient.MAX_BACKOFF_MS)
    }

    @Test
    fun networkFailureAndBadJsonAreReportedNotThrown() {
        val offline = client(FakeHttp { _, _ -> throw IOException("timeout") })
            .poll(47.61, -122.33, 15.0, 8000, "", catalog, 0L)
        assertFalse(offline.ok)
        assertEquals(AdsbAircraftClient.STATUS_OFFLINE, offline.status)

        val garbage = client(FakeHttp { _, _ -> AdsbHttpResponse(200, "<html>cloudflare</html>") })
            .poll(47.61, -122.33, 15.0, 8000, "", catalog, 0L)
        assertFalse(garbage.ok)
        assertEquals(AdsbAircraftClient.STATUS_BAD_DATA, garbage.status)
    }

    @Test
    fun rejectedKeyFallsBackKeyless() {
        val http = FakeHttp { url, _ ->
            if (url.contains("adsb.lol")) AdsbHttpResponse(401, "") else AdsbHttpResponse(200, liveJson)
        }
        val r = client(http).poll(47.61, -122.33, 15.0, 8000, "bad", catalog, 0L)
        assertTrue(r.ok)
        assertEquals(AdsbAircraftClient.STATUS_OK_FALLBACK, r.status)
    }

    @Test
    fun backoffSchedule() {
        assertEquals(60_000L, AdsbAircraftClient.backoffMs(1, null))
        assertEquals(120_000L, AdsbAircraftClient.backoffMs(2, null))
        assertEquals(AdsbAircraftClient.MAX_BACKOFF_MS, AdsbAircraftClient.backoffMs(9, null))
        assertEquals(90_000L, AdsbAircraftClient.backoffMs(1, 90))
        assertEquals(AdsbAircraftClient.MIN_RETRY_MS, AdsbAircraftClient.backoffMs(1, 1))
        assertEquals(AdsbAircraftClient.MAX_BACKOFF_MS, AdsbAircraftClient.backoffMs(1, 86_400))
    }

    @Test
    fun aLocalNetworkFailureIsNotTreatedAsARateLimit() {
        // Field bug: a Wi-Fi to cellular handover made both endpoints throw, both were backed off
        // exponentially, and aircraft detection stayed off for minutes after the signal returned.
        var online = false
        val http = FakeHttp { _, _ -> if (online) AdsbHttpResponse(200, liveJson) else throw IOException("no route to host") }
        val c = client(http)
        repeat(6) { i ->
            val r = c.poll(47.61, -122.33, 15.0, 8000, "", catalog, i * AdsbAircraftClient.LOCAL_RETRY_MS)
            assertFalse(r.ok)
            assertEquals(AdsbAircraftClient.STATUS_OFFLINE, r.status)
            assertEquals("Flat retry, never growing", AdsbAircraftClient.LOCAL_RETRY_MS, r.nextPollDelayMs)
        }
        assertEquals("Both endpoints are tried on every poll: nothing was backed off", 12, http.calls.size)

        online = true
        val back = c.poll(47.61, -122.33, 15.0, 8000, "", catalog, 6 * AdsbAircraftClient.LOCAL_RETRY_MS)
        assertTrue("Works on the first poll after the connection returns", back.ok)
        assertEquals(AdsbAircraftClient.STATUS_OK, back.status)
    }

    @Test
    fun aRateLimitStillBacksOffUnlikeALocalFailure() {
        val http = FakeHttp { _, _ -> AdsbHttpResponse(429, "", retryAfterSec = 300) }
        val c = client(http)
        val first = c.poll(47.61, -122.33, 15.0, 8000, "", catalog, 0L)
        assertEquals(AdsbAircraftClient.STATUS_RATE_LIMITED, first.status)
        assertTrue("The servers answered: honour their backoff", first.nextPollDelayMs > AdsbAircraftClient.LOCAL_RETRY_MS)
        val calls = http.calls.size
        c.poll(47.61, -122.33, 15.0, 8000, "", catalog, AdsbAircraftClient.LOCAL_RETRY_MS)
        assertEquals("No request while backed off", calls, http.calls.size)
    }

    @Test
    fun anEndpointThatIsDownWhileTheOtherAnswersIsBackedOff() {
        val http = FakeHttp { url, _ ->
            if (url.contains("adsb.lol")) throw IOException("connection refused") else AdsbHttpResponse(200, liveJson)
        }
        val c = client(http)
        val first = c.poll(47.61, -122.33, 15.0, 8000, "", catalog, 0L)
        assertTrue(first.ok)
        assertEquals(AdsbAircraftClient.STATUS_OK_FALLBACK, first.status)
        assertEquals(2, http.calls.size)
        // The network works, so the primary itself is down: it is skipped on the next poll.
        val second = c.poll(47.61, -122.33, 15.0, 8000, "", catalog, AdsbAircraftClient.POLL_INTERVAL_MS)
        assertTrue(second.ok)
        assertEquals(3, http.calls.size)
        assertFalse(http.calls.last().first.contains("adsb.lol"))
    }

    @Test
    fun positionsAreDatedFromWhenTheReplyArrived() {
        val requestStarted = 1_797_470_891_500L
        val replyArrived = requestStarted + 4_000L
        val c = AdsbAircraftClient(http = FakeHttp { _, _ -> AdsbHttpResponse(200, liveJson) }, clock = { replyArrived })
        val m = c.poll(47.61, -122.33, 15.0, 8000, "", catalog, requestStarted).matched.single()
        assertEquals(replyArrived - 2_000L, m.positionTimeMs)
    }
}
