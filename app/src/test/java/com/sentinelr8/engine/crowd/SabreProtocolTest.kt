package com.sentinelr8.engine.crowd

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SabreProtocolTest {

    @Test
    fun handshakeRequestCarriesProtocolVersionReplyActionAndHostIdentity() {
        val obj = Json.parseToJsonElement(
            SabreProtocol.handshakeRequest("com.sentinelr8.sabre.x.DISCOVERY_RESPONSE", "com.sentinelr8", "Sentinel R8")
        ).jsonObject
        assertEquals(1, obj["protocol_version"]!!.jsonPrimitive.int)
        assertEquals("com.sentinelr8.sabre.x.DISCOVERY_RESPONSE", obj["response_action"]!!.jsonPrimitive.content)
        assertEquals("com.sentinelr8", obj["host_package"]!!.jsonPrimitive.content)
        assertEquals("Sentinel R8", obj["host_name"]!!.jsonPrimitive.content)
    }

    @Test
    fun fetchRequestUsesSpecFieldNames() {
        val obj = Json.parseToJsonElement(
            SabreProtocol.fetchRequest("r1", 37.5, -122.25, 4828.0, "reply", "com.sentinelr8", "Sentinel R8")
        ).jsonObject
        assertEquals("r1", obj["request_id"]!!.jsonPrimitive.content)
        assertEquals(37.5, obj["lat"]!!.jsonPrimitive.double, 0.0)
        assertEquals(-122.25, obj["lon"]!!.jsonPrimitive.double, 0.0)
        assertEquals(4828.0, obj["radius_m"]!!.jsonPrimitive.double, 0.0)
        assertEquals("reply", obj["response_action"]!!.jsonPrimitive.content)
        assertEquals("com.sentinelr8", obj["host_package"]!!.jsonPrimitive.content)
    }

    @Test
    fun parsesSabrePlusDiscoveryResponse() {
        val info = SabreProtocol.parseDiscoveryResponse("app.sabre.wzsabre", FakeSabrePlugin.DISCOVERY)
        assertNotNull(info)
        info!!
        assertEquals("SABRE Plus (CHP, Waze, Caltrans)", info.name)
        assertEquals("app.sabre.wzsabre.REQUEST", info.requestAction)
        assertEquals("app.sabre.wzsabre.SHUTDOWN", info.shutdownAction)
        assertEquals("app.sabre.wzsabre.AltStartupActivity", info.alternativeStartupActivity)
        assertEquals("SABRE Plus", SabreCrowdClient.shortName(info.name))
    }

    @Test
    fun discoveryWithoutRequestActionOrJsonIsRejected() {
        assertNull(SabreProtocol.parseDiscoveryResponse("app.sabre.x", """{"id":"x","name":"X"}"""))
        assertNull(SabreProtocol.parseDiscoveryResponse("app.sabre.x", "not json"))
        assertNull(SabreProtocol.parseDiscoveryResponse("app.sabre.x", null))
    }

    @Test
    fun fetchResponseKeepsOnlyPoliceAndSkipsMalformedAlerts() {
        val body = FakeSabrePlugin.fetchResponse(
            "r1",
            listOf(
                FakeSabrePlugin.alert("waze", "p1", "POLICE_HIDING", 37.0, -122.0, confirmTs = 1_700_000_100),
                FakeSabrePlugin.alert("waze", "h1", "HAZARD_ON_ROAD_OBJECT", 37.0, -122.0),
                FakeSabrePlugin.alert("chp", "p2", "POLICE_VISIBLE", 37.1, -122.0, street = null),
                FakeSabrePlugin.alert("waze", "bad", "POLICE", 123.0, -122.0),
                """{"alert_source":"waze","alert_id":"nolat","type":"POLICE","lon":-122.0}""",
                "\"not-an-object\""
            )
        )
        val batch = SabreProtocol.parseFetchResponse(body)!!
        assertNull(batch.errorMessage)
        assertEquals(6, batch.totalAlerts)
        assertEquals(listOf("waze:p1", "chp:p2"), batch.policeAlerts.map { it.uuid })
        val p1 = batch.policeAlerts[0]
        assertEquals("POLICE_HIDING", p1.subtype)
        assertEquals("I-280 N", p1.street)
        assertEquals(1_700_000_000_000L, p1.pubMillis)
        assertTrue(p1.confirmed)
        assertFalse(batch.policeAlerts[1].confirmed)
        assertNull(batch.policeAlerts[1].street)
    }

    @Test
    fun errorResponseIsReportedNotParsedAsEmpty() {
        val batch = SabreProtocol.parseFetchResponse(
            """{"request_id":"r9","error_message":"plugin error: IOException","response":null}"""
        )!!
        assertEquals("plugin error: IOException", batch.errorMessage)
        assertTrue(batch.policeAlerts.isEmpty())
    }

    @Test
    fun blankErrorMessageWithValidResponseIsIgnored() {
        val body = """{"request_id":"r10","error_message":"","response":{"n_batches":1,"batch_id":0,"alerts":[${FakeSabrePlugin.alert("waze", "p1", "POLICE_VISIBLE", 37.0, -122.0)}]}}"""
        val batch = SabreProtocol.parseFetchResponse(body)!!
        assertNull(batch.errorMessage)
        assertEquals(1, batch.policeAlerts.size)
    }

    @Test
    fun batchFieldsAreReadAndClamped() {
        val b = SabreProtocol.parseFetchResponse(FakeSabrePlugin.fetchResponse("r", emptyList(), nBatches = 3, batchId = 7))!!
        assertEquals(3, b.nBatches)
        assertEquals(2, b.batchId)
        assertNull(SabreProtocol.parseFetchResponse("""{"response":{}}"""))
    }

    @Test
    fun discoveryReplyCannotRenameThePluginPackageAndBlankFieldsAreDropped() {
        val info = SabreProtocol.parseDiscoveryResponse(
            "app.sabre.wzsabre",
            """{"name":"  ","package_name":"com.sentinelr8","request_action":"app.sabre.wzsabre.REQUEST",
                "shutdown_action":"","alternative_startup_activity":".AltStartupActivity"}"""
        )!!
        assertEquals("app.sabre.wzsabre", info.packageName)
        assertEquals("app.sabre.wzsabre", info.name)
        assertNull(info.shutdownAction)
        assertEquals("app.sabre.wzsabre.AltStartupActivity", info.alternativeStartupActivity)
        assertNull(SabreProtocol.parseDiscoveryResponse("app.sabre.x", """{"request_action":"  "}"""))
    }

    @Test
    fun zeroConfirmTsIsNotAConfirmation() {
        fun confirmed(fields: String) = SabreProtocol.parseFetchResponse(
            FakeSabrePlugin.fetchResponse(
                "r1",
                listOf("""{"alert_source":"waze","alert_id":"c","type":"POLICE_VISIBLE","lat":47.6,"lon":-122.2$fields}""")
            )
        )!!.policeAlerts.single().confirmed
        assertFalse(confirmed(""","confirm_ts":0"""))
        assertFalse(confirmed(""","confirm_ts":null,"n_confirmations":0"""))
        assertTrue(confirmed(""","confirm_ts":1700000100"""))
        assertTrue("Quoted numbers, as in the spec's examples", confirmed(",\"n_confirmations\":\"2\""))
    }

    @Test
    fun reportTsInSecondsOrMillisecondsBothBecomeMillis() {
        fun pub(ts: String) = SabreProtocol.parseFetchResponse(
            FakeSabrePlugin.fetchResponse(
                "r1",
                listOf("""{"alert_source":"waze","alert_id":"t","type":"POLICE_VISIBLE","lat":47.6,"lon":-122.2,"report_ts":$ts}""")
            )
        )!!.policeAlerts.single().pubMillis
        assertEquals(1_700_000_000_000L, pub("1700000000"))
        assertEquals(1_700_000_000_000L, pub("1700000000000"))
        assertEquals(1_700_000_000_000L, pub("\"1700000000\""))
        assertEquals(1_700_000_000_000L, pub("1700000000.5"))
        assertEquals(0L, pub("0"))
        assertEquals(0L, pub("-5"))
    }

    @Test
    fun batchFieldsSentAsFloatsOrStringsAreRead() {
        val b = SabreProtocol.parseFetchResponse(
            """{"request_id":"r","response":{"n_batches":2.0,"batch_id":"1","alerts":[]}}"""
        )!!
        assertEquals(2, b.nBatches)
        assertEquals(1, b.batchId)
    }

    @Test
    fun policeTypeIsPrefixMatched() {
        assertTrue(SabreProtocol.isPoliceType("POLICE"))
        assertTrue(SabreProtocol.isPoliceType("police_with_mobile_camera"))
        assertFalse(SabreProtocol.isPoliceType("ACCIDENT_MAJOR"))
        assertFalse(SabreProtocol.isPoliceType(null))
    }

    @Test
    fun headingDegIsKeptNormalizedOrDroppedWhenUnknown() {
        fun withHeading(h: String) = SabreProtocol.parseFetchResponse(
            FakeSabrePlugin.fetchResponse(
                "r1",
                listOf("""{"alert_source":"waze","alert_id":"h","type":"POLICE_VISIBLE","lat":47.6,"lon":-122.2,"heading_deg":$h}""")
            )
        )!!.policeAlerts.single().headingDegrees
        assertEquals(90.0, withHeading("90")!!, 1e-9)
        assertEquals(0.0, withHeading("360")!!, 1e-9)
        assertEquals(270.0, withHeading("-90")!!, 1e-9)
        assertEquals(359.5, withHeading("359.5")!!, 1e-9)
        assertNull(withHeading("-720"))
        assertNull(withHeading("-720.0"))
        assertNull(withHeading("400"))
        assertNull(withHeading("-361"))
        assertNull(withHeading("null"))
        assertNull(withHeading("\"north\""))
        // The fake plugin, like SABRE Plus, sends -720 for "no direction".
        val batch = SabreProtocol.parseFetchResponse(
            FakeSabrePlugin.fetchResponse("r2", listOf(FakeSabrePlugin.alert("waze", "p", "POLICE", 47.6, -122.2)))
        )!!
        assertNull(batch.policeAlerts.single().headingDegrees)
    }
}
