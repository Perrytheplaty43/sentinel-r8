package com.sentinelr8.engine.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoadNameNormalizerTest {

    private fun key(raw: String) = RoadNameNormalizer.normalize(raw)?.key
    private fun dir(raw: String) = RoadNameNormalizer.normalize(raw)?.direction

    @Test
    fun interstateSpellingsShareOneKeyAndKeepTheDirection() {
        for (s in listOf("Interstate 405", "I-405", "I 405", "i-405", "I-405 N", "I-405 Northbound", "I-405N",
            "Northbound I-405", "NB I-405", "Interstate Highway 405", "I-405 Express Lanes")) {
            assertEquals(s, "I-405", key(s))
        }
        assertNull(dir("Interstate 405"))
        assertEquals('N', dir("I-405 N"))
        assertEquals('N', dir("I-405 Northbound"))
        assertEquals('N', dir("Northbound I-405"))
        assertEquals('S', dir("I-405 S"))
        assertEquals('S', dir("I-405 SB"))
        assertEquals('E', dir("I-90 E"))
        assertEquals('W', dir("I-90 Westbound"))
        assertEquals("I-5", key("I-005"))
        assertEquals(RoadClass.INTERSTATE, RoadNameNormalizer.normalize("I-5")!!.roadClass)
    }

    @Test
    fun usHighwaySpellings() {
        for (s in listOf("US Highway 2", "US-2", "US 2 E", "US2", "U.S. Highway 2", "United States Highway 2")) {
            assertEquals(s, "US-2", key(s))
        }
        assertEquals('E', dir("US 2 E"))
        assertEquals("US-101", key("U.S. Route 101"))
        assertEquals("US-101", key("US-101 N"))
        assertEquals(RoadClass.US_HIGHWAY, RoadNameNormalizer.normalize("US-101")!!.roadClass)
    }

    @Test
    fun stateRouteSpellingsAcrossWesternStates() {
        assertEquals("SR-522", key("State Route 522"))
        assertEquals("SR-522", key("SR-522"))
        assertEquals("SR-522", key("SR 522"))
        assertEquals("SR-522", key("WA-522"))
        assertEquals("SR-522", key("Washington 522"))
        assertEquals("SR-522", key("WA State Route 522"))
        assertEquals("SR-99", key("CA-99"))
        assertEquals("SR-99", key("California State Route 99"))
        assertEquals("SR-26", key("OR-26"))
        assertEquals("SR-26", key("Oregon 26"))
        assertEquals("SR-55", key("ID-55"))
        assertEquals("SR-160", key("NV-160"))
        assertEquals("SR-87", key("AZ-87"))
        assertEquals("SR-89", key("UT-89"))
        assertEquals("SR-89", key("Utah 89"))
        assertEquals("SR-200", key("MT-200"))
        assertEquals("SR-22", key("WY-22"))
        assertEquals("SR-71", key("SH-71"))
        assertEquals("SR-520", key("Hwy 520"))
        assertEquals("SR-99", key("Highway 99"))
        assertEquals('W', dir("SR-520 W"))
        assertEquals('E', dir("WA-520 EB"))
        assertEquals(RoadClass.STATE_ROUTE, RoadNameNormalizer.normalize("WA-520")!!.roadClass)
    }

    @Test
    fun bareHighwayMatchesEitherUsOrStateRoute() {
        val hwy2 = RoadNameNormalizer.normalize("Hwy 2")!!
        assertTrue("US-2" in hwy2.allKeys)
        assertTrue("SR-2" in hwy2.allKeys)
        assertEquals(RoadMatchResult.SAME_ROAD_SAME_DIR, RoadNameNormalizer.compareRoads("Hwy 2", "US-2", 0f, false))
    }

    @Test
    fun localStreetsNormalizeSuffixesQuadrantsAndPunctuation() {
        assertEquals("NE 116TH ST", key("NE 116th St"))
        assertEquals("NE 116TH ST", key("Northeast 116th Street"))
        assertEquals("NE 116TH ST", key("N.E. 116th St."))
        assertEquals("MAIN ST N", key("Main Street North"))
        assertEquals("MAIN ST N", key("Main St N"))
        assertEquals("BELLEVUE WAY NE", key("Bellevue Way Northeast"))
        assertEquals("N CREEK PKWY", key("North Creek Parkway"))
        assertEquals("N CREEK PKWY", key("North Creek Pkwy"))
        assertEquals("140TH AVE NE", key("140th Avenue Northeast"))
        assertEquals("LAKE WASHINGTON BLVD", key("Lake Washington Boulevard"))
        assertEquals("OLD REDMOND RD", key("Old Redmond Road"))
        assertEquals("NE 8TH ST", key("Exit 13: NE 8th St"))
        assertEquals("SUNSET DR", key("Sunset Drive"))
        assertEquals("ELM LN", key("Elm Lane"))
        assertEquals("WAY", key("Way"))
        // Local streets never get a travel direction: a trailing N is a quadrant.
        assertNull(dir("Main St N"))
        assertEquals(RoadClass.LOCAL, RoadNameNormalizer.normalize("Main St N")!!.roadClass)
    }

    @Test
    fun blankAndConcurrentNames() {
        assertNull(RoadNameNormalizer.normalize(null))
        assertNull(RoadNameNormalizer.normalize("   "))
        val both = RoadNameNormalizer.normalizeAll("I-5 N / US-101 N")
        assertEquals(listOf("I-5", "US-101"), both.map { it.key })
        assertEquals(RoadMatchResult.SAME_ROAD_SAME_DIR, RoadNameNormalizer.compareRoads("US-101", "I-5 N / US-101 N", 0f, true))
    }

    @Test
    fun compareSameRoadSameDirection() {
        assertEquals(RoadMatchResult.SAME_ROAD_SAME_DIR,
            RoadNameNormalizer.compareRoads("Interstate 405", "I-405 N", 0f, true))
        assertEquals(RoadMatchResult.SAME_ROAD_SAME_DIR,
            RoadNameNormalizer.compareRoads("I-405", "I-405 N", 40f, true))
        assertEquals(RoadMatchResult.SAME_ROAD_SAME_DIR,
            RoadNameNormalizer.compareRoads("Northeast 116th Street", "NE 116th St", 90f, true))
        assertEquals(RoadMatchResult.SAME_ROAD_SAME_DIR,
            RoadNameNormalizer.compareRoads("Washington 520", "SR-520 W", 270f, true))
    }

    @Test
    fun compareOppositeDirectionNeedsAClearHeading() {
        assertEquals(RoadMatchResult.SAME_ROAD_OPPOSITE_DIR,
            RoadNameNormalizer.compareRoads("I-405", "I-405 S", 0f, true))
        assertEquals("North +/- 65 deg is still opposite to S", RoadMatchResult.SAME_ROAD_OPPOSITE_DIR,
            RoadNameNormalizer.compareRoads("I-405", "I-405 S", 300f, true))
        assertEquals(RoadMatchResult.SAME_ROAD_OPPOSITE_DIR,
            RoadNameNormalizer.compareRoads("I-90", "I-90 W", 95f, true))
        assertEquals("Heading invalid: never guess opposite", RoadMatchResult.SAME_ROAD_SAME_DIR,
            RoadNameNormalizer.compareRoads("I-405", "I-405 S", 0f, false))
        assertEquals("A northbound freeway running east on a curve is not muted on a guess",
            RoadMatchResult.SAME_ROAD_SAME_DIR,
            RoadNameNormalizer.compareRoads("I-405", "I-405 S", 90f, true))
        assertEquals("Both names carry directions", RoadMatchResult.SAME_ROAD_OPPOSITE_DIR,
            RoadNameNormalizer.compareRoads("I-405 N", "I-405 S", 0f, false))
    }

    @Test
    fun compareDifferentAndUnknownRoads() {
        assertEquals(RoadMatchResult.DIFFERENT_ROAD,
            RoadNameNormalizer.compareRoads("I-405", "NE 116th St", 0f, true))
        assertEquals(RoadMatchResult.DIFFERENT_ROAD,
            RoadNameNormalizer.compareRoads("I-405", "I-5 N", 0f, true))
        assertEquals(RoadMatchResult.DIFFERENT_ROAD,
            RoadNameNormalizer.compareRoads("NE 8th St", "NE 4th St", 0f, true))
        assertEquals(RoadMatchResult.DIFFERENT_ROAD,
            RoadNameNormalizer.compareRoads("SR-520", "SR-522", 0f, true))
        // State routes often carry a local name too (SR-99 is Aurora Ave N): fall back to geometry.
        assertEquals(RoadMatchResult.UNKNOWN,
            RoadNameNormalizer.compareRoads("Aurora Avenue North", "SR-99 N", 0f, true))
        assertEquals(RoadMatchResult.UNKNOWN,
            RoadNameNormalizer.compareRoads("SR-522", "Lake City Way NE", 0f, true))
        assertEquals(RoadMatchResult.UNKNOWN, RoadNameNormalizer.compareRoads(null, "I-405 N", 0f, true))
        assertEquals(RoadMatchResult.UNKNOWN, RoadNameNormalizer.compareRoads("I-405", null, 0f, true))
        assertEquals(RoadMatchResult.UNKNOWN, RoadNameNormalizer.compareRoads("", "  ", 0f, true))
    }

    @Test
    fun angularDifferenceWrapsAround() {
        assertEquals(20.0, RoadNameNormalizer.angularDifference(350.0, 10.0), 1e-9)
        assertEquals(180.0, RoadNameNormalizer.angularDifference(0.0, 180.0), 1e-9)
        assertEquals(90.0, RoadNameNormalizer.angularDifference(-45.0, 45.0), 1e-9)
    }

    @Test
    fun atFreewaySpeedALocalRoadVsAnInterstateReportIsUnknownNotDifferent() {
        // Field regression: the geocoder named the overpass street while the car was on the
        // interstate, and a police report on the interstate was muted as "different road".
        assertEquals(RoadMatchResult.UNKNOWN,
            RoadNameNormalizer.compareRoads("Main St", "I-80 E", 90f, true, speedMph = 62f))
        assertEquals("Slow: really on the local road", RoadMatchResult.DIFFERENT_ROAD,
            RoadNameNormalizer.compareRoads("Main St", "I-80 E", 90f, true, speedMph = 30f))
        assertEquals("Two interstates still differ", RoadMatchResult.DIFFERENT_ROAD,
            RoadNameNormalizer.compareRoads("I-70", "I-80 E", 90f, true, speedMph = 62f))
    }

    @Test
    fun localNamesThatMayBeTheSameStreetAreUnknownNotDifferent() {
        fun cmp(a: String, b: String) = RoadNameNormalizer.compareRoads(a, b, 0f, true)
        // A wrong "different road" mutes a real report: a quadrant, ordinal ending or missing type
        // alone is not enough to call two names different.
        assertEquals(RoadMatchResult.UNKNOWN, cmp("N Main St", "Main St"))
        assertEquals(RoadMatchResult.UNKNOWN, cmp("Aurora Ave N", "N Aurora Ave"))
        assertEquals(RoadMatchResult.UNKNOWN, cmp("N 45th St", "NE 45th St"))
        assertEquals(RoadMatchResult.UNKNOWN, cmp("NE 116 St", "NE 116th St"))
        assertEquals(RoadMatchResult.UNKNOWN, cmp("Main", "Main St"))
        // ...but these are different roads, and still never the same one.
        assertEquals(RoadMatchResult.DIFFERENT_ROAD, cmp("Main St", "Main Ave"))
        assertEquals(RoadMatchResult.DIFFERENT_ROAD, cmp("1st Ave", "11th Ave"))
        assertEquals(RoadMatchResult.DIFFERENT_ROAD, cmp("NE 116th St", "116th Ave NE"))
        assertEquals("Lettered streets", RoadMatchResult.DIFFERENT_ROAD, cmp("N St", "S St"))
        assertEquals(RoadMatchResult.DIFFERENT_ROAD, cmp("NE 8th St", "NE 4th St"))
    }

    @Test
    fun spelledOrdinalsNameWordsApostrophesAndMoreStreetTypes() {
        assertEquals("1ST AVE", key("First Avenue"))
        assertEquals(key("1st Ave"), key("First Ave"))
        assertEquals(key("St Johns Rd"), key("Saint Johns Road"))
        assertEquals(key("Mt Baker Dr"), key("Mount Baker Drive"))
        assertEquals("OBRIEN DR", key("O'Brien Drive"))
        assertEquals("OBRIEN DR", key("O\u2019Brien Dr"))
        assertEquals(key("Burke Gilman Trl"), key("Burke Gilman Trail"))
        assertEquals(key("Pennsylvania Tpke"), key("Pennsylvania Turnpike"))
        assertEquals(RoadMatchResult.SAME_ROAD_SAME_DIR,
            RoadNameNormalizer.compareRoads("Second Avenue", "2nd Ave", 0f, true))
        assertEquals(RoadMatchResult.DIFFERENT_ROAD,
            RoadNameNormalizer.compareRoads("First Ave", "11th Ave", 0f, true))
    }

    @Test
    fun stateRoutesOutsideTheWest() {
        assertEquals("SR-71", key("TX-71"))
        assertEquals("SR-71", key("Texas 71"))
        assertEquals("SR-17", key("NY 17"))
        assertEquals("SR-54", key("North Carolina 54"))
        assertEquals("SR-84", key("State Rd 84"))
        assertEquals("SR-9", key("Rt 9"))
        assertEquals(RoadMatchResult.SAME_ROAD_SAME_DIR,
            RoadNameNormalizer.compareRoads("Texas 71", "TX-71 E", 90f, true))
        // Nebraska's code is not read as a prefix: this is a quadrant street.
        assertEquals(RoadClass.LOCAL, RoadNameNormalizer.normalize("NE 8 St")!!.roadClass)
        assertEquals(RoadClass.LOCAL, RoadNameNormalizer.normalize("De Anza Blvd")!!.roadClass)
    }
}
