package com.sentinelr8.engine.aircraft

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.StringReader

class PoliceAircraftCatalogTest {

    private val csv = """
        # comment line
        hex,registration,type,operator,tag
        A3323A,N305DK,C206,Washington State Patrol,plane-alert-db
        a1b2c3,N1KC,B407,King County Sheriff,FAA registry
        ZZZZZZ,NBAD,C172,Malformed Hex,x
        A00001,N1
    """.trimIndent()

    private val catalog = PoliceAircraftCatalog.parse(csv.lineSequence())

    private fun ac(
        hex: String = "ABCDEF",
        callsign: String? = null,
        type: String? = null,
        alt: Int? = 1500,
        gs: Double? = 90.0,
        ownOp: String? = null,
        desc: String? = null,
        onGround: Boolean = false
    ) = AdsbAircraft(
        hex = hex, callsign = callsign, type = type, altBaroFt = alt, groundSpeedKt = gs,
        ownOp = ownOp, desc = desc, onGround = onGround, lat = 47.6, lon = -122.3, seenSec = 1.0
    )

    @Test
    fun parsesRowsSkipsCommentsHeaderAndMalformedLines() {
        assertEquals(2, catalog.size)
        val wsp = catalog.lookup("A3323A")!!
        assertEquals("N305DK", wsp.registration)
        assertEquals("C206", wsp.type)
        assertEquals("Washington State Patrol", wsp.operator)
        assertEquals("plane-alert-db", wsp.tag)
    }

    @Test
    fun byteOrderMarkAndQuotedFieldsDoNotShiftColumns() {
        val c = PoliceAircraftCatalog.parse(
            sequenceOf(
                "\uFEFFA00001,N1,B407,Foo Police,plane-alert-db",
                "A00002,N2,\"Bell 407, GXi\",\"Bar County Sheriff \"\"Air\"\"\",FAA registry",
                ""
            )
        )
        assertEquals("A BOM on the first data row must not drop it", "Foo Police", c.lookup("A00001")?.operator)
        val bar = c.lookup("A00002")!!
        assertEquals("BELL 407, GXI", bar.type)
        assertEquals("Bar County Sheriff \"Air\"", bar.operator)
        assertEquals("FAA registry", bar.tag)
        assertEquals(listOf("a", "b,c", ""), PoliceAircraftCatalog.splitCsvLine("a,\"b,c\","))
    }

    @Test
    fun icaoHexLookupIsCaseInsensitiveAndAcceptsNonIcaoMarker() {
        assertNotNull(catalog.lookup("a3323a"))
        assertNotNull(catalog.lookup(" A1B2C3 "))
        assertNotNull("readsb marks non-ICAO addresses with '~'", catalog.lookup("~a3323a"))
        assertNull(catalog.lookup("A3323"))
        assertNull(catalog.lookup(null))
        assertNull(catalog.lookup("FFFFFF"))
    }

    @Test
    fun hexMatchWinsAndCarriesCatalogMetadata() {
        val m = PoliceAircraftMatcher.match(ac(hex = "a3323a", type = null), catalog, 8000)!!
        assertEquals(AircraftMatchKind.HEX_DB, m.kind)
        assertEquals("Washington State Patrol", m.operator)
        assertEquals("C206", m.type)
        assertEquals("N305DK", m.registration)
        assertTrue(m.evidence.startsWith("ICAO A3323A"))
    }

    @Test
    fun liveTypeAndRegistrationOverrideCatalogValues() {
        val m = PoliceAircraftMatcher.match(
            ac(hex = "A3323A", type = "C182").copy(registration = "N999WS"), catalog, 8000
        )!!
        assertEquals("C182", m.type)
        assertEquals("N999WS", m.registration)
    }

    @Test
    fun heuristicMatchesOwnerKeywords() {
        val m = PoliceAircraftMatcher.match(ac(ownOp = "Snohomish County Sheriff Office", type = "B407"), catalog, 8000)!!
        assertEquals(AircraftMatchKind.OWNER_KEYWORD, m.kind)
        assertEquals("Snohomish County Sheriff Office", m.operator)
        assertNotNull(PoliceAircraftMatcher.match(ac(desc = "STATE TROOPER AIR UNIT"), catalog, 8000))
        assertNotNull(PoliceAircraftMatcher.match(ac(ownOp = "Idaho State Police Air Support"), catalog, 8000))
    }

    @Test
    fun ownerKeywordSkipsNonLawEnforcementOwners() {
        // A parish "Police Jury" is Louisiana local government: its low, slow sprayers are not police.
        assertNull(PoliceAircraftMatcher.match(ac(ownOp = "Calcasieu Parish Police Jury", type = "AT50"), catalog, 8000))
        assertNull(PoliceAircraftMatcher.match(ac(ownOp = "East Baton Rouge Mosquito Abatement and Police"), catalog, 8000))
        assertNull(PoliceAircraftMatcher.match(ac(ownOp = "State University Police Aviation Program"), catalog, 8000))
        assertNotNull(PoliceAircraftMatcher.match(ac(ownOp = "Jefferson Parish Sheriff"), catalog, 8000))
    }

    @Test
    fun callsignHeuristicOnlyForLightPlanesAndHelicopters() {
        val heli = PoliceAircraftMatcher.match(ac(callsign = "GUARDIAN1", type = "B407"), catalog, 8000)!!
        assertEquals(AircraftMatchKind.CALLSIGN, heli.kind)
        assertNotNull(PoliceAircraftMatcher.match(ac(callsign = "TROOPER4", type = "C182"), catalog, 8000))
        assertNotNull(PoliceAircraftMatcher.match(ac(callsign = "FIREBIRD10", type = "AS50"), catalog, 8000))
        assertNull("Business jet with an LE-looking callsign", PoliceAircraftMatcher.match(ac(callsign = "PATROL1", type = "C25C"), catalog, 8000))
        assertNull("Unknown type", PoliceAircraftMatcher.match(ac(callsign = "GUARDIAN1", type = null), catalog, 8000))
        assertNull("Callsign must start with the prefix", PoliceAircraftMatcher.match(ac(callsign = "N123WSP", type = "C172"), catalog, 8000))
    }

    @Test
    fun heuristicRejectsAirlinersHeaviesFastAndHighAircraft() {
        assertNull(PoliceAircraftMatcher.match(ac(callsign = "PATROL1", type = "B738", ownOp = "POLICE"), catalog, 8000))
        assertNull(PoliceAircraftMatcher.match(ac(ownOp = "Police Air Support", type = "E75L"), catalog, 8000))
        assertNull(PoliceAircraftMatcher.match(ac(ownOp = "Police Air Support", type = "A320"), catalog, 8000))
        assertNull(PoliceAircraftMatcher.match(ac(ownOp = "Police Air Support", type = "CRJ9"), catalog, 8000))
        assertNull("> 220 kt", PoliceAircraftMatcher.match(ac(ownOp = "Police", gs = 250.0), catalog, 8000))
        assertNull("Above ceiling", PoliceAircraftMatcher.match(ac(ownOp = "Police", alt = 9000), catalog, 8000))
        assertNull("On the ground", PoliceAircraftMatcher.match(ac(ownOp = "Police", alt = null, onGround = true), catalog, 8000))
        assertNull("Nothing LE about it", PoliceAircraftMatcher.match(ac(callsign = "N12345", type = "C172"), catalog, 8000))
    }

    @Test
    fun loaderParsesOnceLazilyAndFallsBackToEmptyOnFailure() = runTest {
        var opens = 0
        val loader = PoliceAircraftCatalogLoader { opens++; StringReader(csv) }
        assertEquals(0, opens)
        val first = loader.get()
        val second = loader.get()
        assertSame(first, second)
        assertEquals(1, opens)
        assertEquals(2, first.size)

        val broken = PoliceAircraftCatalogLoader { throw java.io.IOException("missing asset") }
        assertSame(PoliceAircraftCatalog.EMPTY, broken.get())
    }

    /** The bundled asset: lean, US law enforcement only, with the major Western agencies present. */
    @Test
    fun bundledCatalogIsLeanAndCoversWesternAgencies() {
        val file = listOf(
            File("src/main/assets/police_aircraft.csv"),
            File("app/src/main/assets/police_aircraft.csv")
        ).first { it.exists() }
        val text = file.readText()
        assertTrue("Attribution header", text.contains("sdr-enthusiasts/plane-alert-db") && text.contains("ODbL"))
        val bundled = file.bufferedReader().use { PoliceAircraftCatalog.parse(it) }
        assertTrue("size ${bundled.size}", bundled.size in 500..3000)
        assertEquals("Washington State Patrol", bundled.lookup("A3323A")?.operator)

        val operators = text.lineSequence().filter { !it.startsWith("#") }.map { it.split(',').getOrElse(3) { "" } }.toSet()
        val required = listOf(
            "Washington State Patrol", "King County Sheriff", "Snohomish County Sheriff", "Oregon State Police",
            "California Highway Patrol", "Los Angeles Police Dept", "Los Angeles County Sheriff",
            "Arizona Department of Public Safety", "Phoenix Police Dept", "Las Vegas Metropolitan Police",
            "Montana Highway Patrol", "Utah County Sheriff", "Washoe County Sheriff"
        )
        val missing = required.filter { it !in operators }
        assertTrue("Missing agencies: $missing", missing.isEmpty())

        // Every row: 6-hex US ICAO address (A00001..ADF7C7).
        val usRange = 0xA00001..0xADF7C7
        text.lineSequence().filter { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("hex,") }.forEach { line ->
            val hex = line.substringBefore(',')
            assertTrue("Not a US ICAO hex: $line", hex.toInt(16) in usRange)
        }
    }
}
