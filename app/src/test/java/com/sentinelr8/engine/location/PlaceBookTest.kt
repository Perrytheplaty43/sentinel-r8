package com.sentinelr8.engine.location

import com.sentinelr8.engine.location.PlaceBook.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PlaceBookTest {
    private val lat0 = 47.0
    private val lon0 = -122.0
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val t0 = 500_000 * hour

    /** A point [m] metres north of the start of a straight road. */
    private fun north(m: Double) = lat0 + m / 111_320.0

    /**
     * The car drives north past a router standing [placeM] along the road, from 300 m before it to 300 m
     * after at 15 m/s, with one position fix and (when [heard]) one reading a second within 150 m. Then two
     * quiet minutes, so the hearing and the pass are both over. Returns what the book said at the closest reading.
     */
    private fun PlaceBook.driveBy(key: String, placeM: Double, startMs: Long, heard: Boolean = true, live: Boolean = true, top: Int = -60): PlaceBook.Said {
        var said = PlaceBook.Said(Kind.NEW)
        var t = startMs
        var m = placeM - 300.0
        while (m <= placeM + 300.0) {
            onCar(north(m), lon0, t, live)
            if (heard && abs(m - placeM) <= 150.0) {
                val s = onHearing(key, north(m), lon0, top - (abs(m - placeM) / 5.0).toInt(), t)
                if (abs(m - placeM) < 8.0) said = s
            }
            m += 15.0; t += 1_000L
        }
        onCar(north(placeM + 400.0), lon0, t + 120_000L, live)
        return said
    }

    @Test
    fun aRouterMetForTheFirstTimeIsNew_andHereBeforeLaterThatDay() {
        val book = PlaceBook()
        assertEquals(Kind.NEW, book.driveBy("a", 1_000.0, t0).kind)
        assertEquals(1, book.places)
        val again = book.driveBy("a", 1_000.0, t0 + 2 * hour)
        assertEquals(Kind.HERE_BEFORE, again.kind)
        assertEquals(1, again.days)
    }

    @Test
    fun foundAtItsPlaceOnASecondDay_itIsAlwaysHere() {
        val book = PlaceBook()
        book.driveBy("a", 1_000.0, t0)
        // Already while it is being heard there on the second day.
        assertEquals(Kind.ALWAYS_HERE, book.driveBy("a", 1_000.0, t0 + day).kind)
        val after = book.say("a", north(1_000.0), lon0, t0 + day + hour)
        assertEquals(Kind.ALWAYS_HERE, after.kind)
        assertEquals(2, after.days)
    }

    @Test
    fun hearingsOfOneEveningAreOneDay() {
        val book = PlaceBook()
        book.driveBy("a", 1_000.0, t0)
        book.driveBy("a", 1_000.0, t0 + 2 * hour)
        book.driveBy("a", 1_000.0, t0 + 5 * hour)
        val s = book.say("a", north(1_000.0), lon0, t0 + 6 * hour)
        assertEquals(Kind.HERE_BEFORE, s.kind)
        assertEquals(1, s.days)
    }

    @Test
    fun heardAMileAway_itMovesAtOnce_andItsPlaceIsThrownAway() {
        val book = PlaceBook()
        book.driveBy("a", 1_000.0, t0)
        book.driveBy("a", 1_000.0, t0 + day)
        // The very first reading two miles up the road already says so.
        assertEquals(Kind.MOVES, book.onHearing("a", north(4_000.0), lon0, -70, t0 + 2 * day).kind)
        book.driveBy("a", 4_000.0, t0 + 2 * day + 1_000L)
        assertEquals(0, book.places)
        assertEquals(1, book.size)
        // Back where it used to be found it is still a vehicle, and the text of the book holds no place for it.
        assertEquals(Kind.MOVES, book.say("a", north(1_000.0), lon0, t0 + 3 * day).kind)
        val text = book.encode()
        assertTrue(text.contains("a,M,"))
        assertFalse(text.contains("47.0"))
        // It never gets a place again.
        book.driveBy("a", 4_000.0, t0 + 4 * day)
        book.driveBy("a", 4_000.0, t0 + 5 * day)
        assertEquals(0, book.places)
        assertEquals(Kind.MOVES, book.say("a", north(4_000.0), lon0, t0 + 6 * day).kind)
    }

    @Test
    fun aStrongRouterCaughtFaintlyAMileAway_staysWhereItIs() {
        val book = PlaceBook()
        book.driveBy("a", 1_000.0, t0)
        // From another road a mile off the receiver catches it at -93: open air alone allows that from its place.
        var said = PlaceBook.Said(Kind.NEW)
        for (i in 0..6) said = book.onHearing("a", north(2_600.0 + 15.0 * i), lon0, -93 - i % 2, t0 + 3 * hour + i * 1_000L)
        assertEquals(Kind.UNSURE, said.kind)
        book.onCar(north(4_000.0), lon0, t0 + 4 * hour, true)
        assertEquals(1, book.places)
        assertEquals(Kind.ALWAYS_HERE, book.driveBy("a", 1_000.0, t0 + day).kind)
        // The same distance at nearly its best level is another matter.
        for (i in 0..3) said = book.onHearing("a", north(2_600.0), lon0, -70, t0 + 2 * day + i * 1_000L)
        assertEquals(Kind.MOVES, said.kind)
        assertEquals(0, book.places)
    }

    @Test
    fun oneWildFixDoesNotMakeItMove() {
        val book = PlaceBook()
        book.driveBy("a", 1_000.0, t0)
        // One reading stamped with a position two miles off, in the middle of an ordinary pass the next day.
        book.onHearing("a", north(4_500.0), lon0, -75, t0 + day - 1_000L)
        val s = book.driveBy("a", 1_000.0, t0 + day)
        assertEquals(Kind.ALWAYS_HERE, s.kind)
        assertEquals(1, book.places)
    }

    @Test
    fun heardFromAnotherStreet_nothingIsCounted() {
        val book = PlaceBook()
        book.driveBy("a", 1_000.0, t0)
        // The next day its strongest reading is taken 600 m from the kept place: neither the same place nor a mile off.
        val there = book.driveBy("a", 1_600.0, t0 + day)
        assertEquals(Kind.UNSURE, there.kind)
        val s = book.say("a", north(1_000.0), lon0, t0 + day + hour)
        assertEquals(Kind.HERE_BEFORE, s.kind)
        assertEquals(1, s.days)
    }

    @Test
    fun missingOnPasses_itIsSometimesHere() {
        val book = PlaceBook()
        book.driveBy("a", 1_000.0, t0)
        book.driveBy("a", 1_000.0, t0 + day)
        for (i in 2..4) book.driveBy("a", 1_000.0, t0 + i * day, heard = false)
        val s = book.say("a", north(1_000.0), lon0, t0 + 5 * day)
        assertEquals(Kind.SOMETIMES_HERE, s.kind)
        assertEquals(4, s.passes)
        assertEquals(1, s.heard)
    }

    @Test
    fun metOnceAndNeverThereAgain_itIsForgotten() {
        val book = PlaceBook()
        book.driveBy("a", 1_000.0, t0)
        for (i in 1..3) book.driveBy("a", 1_000.0, t0 + i * day, heard = false)
        assertEquals(0, book.size)
        assertEquals(Kind.NEW, book.say("a", north(1_000.0), lon0, t0 + 4 * day).kind)
        assertTrue(book.near(north(1_000.0), lon0, 400.0, t0 + 4 * day).isEmpty())
    }

    @Test
    fun heardOnEveryPass_itStaysAlwaysHere() {
        val book = PlaceBook()
        for (i in 0..5) book.driveBy("a", 1_000.0, t0 + i * day)
        val s = book.say("a", north(1_000.0), lon0, t0 + 6 * day)
        assertEquals(Kind.ALWAYS_HERE, s.kind)
        assertEquals(6, s.days)
        assertEquals(5, s.passes)
        assertEquals(5, s.heard)
    }

    @Test
    fun withoutALiveReceiver_noPassIsCounted() {
        val book = PlaceBook()
        book.driveBy("a", 1_000.0, t0, live = false)
        book.driveBy("a", 1_000.0, t0 + day, live = false)
        for (i in 2..6) book.driveBy("a", 1_000.0, t0 + i * day, heard = false, live = false)
        val s = book.say("a", north(1_000.0), lon0, t0 + 7 * day)
        assertEquals(Kind.ALWAYS_HERE, s.kind)
        assertEquals(0, s.passes)
    }

    @Test
    fun aPlaceOnlyEverHeardWeakly_getsNoPasses() {
        val book = PlaceBook()
        book.driveBy("a", 1_000.0, t0, top = -84)
        book.driveBy("a", 1_000.0, t0 + day, top = -84)
        for (i in 2..5) book.driveBy("a", 1_000.0, t0 + i * day, heard = false)
        val s = book.say("a", north(1_000.0), lon0, t0 + 6 * day)
        assertEquals(Kind.ALWAYS_HERE, s.kind)
        assertEquals(0, s.passes)
    }

    @Test
    fun outAndBackWithinTenMinutes_isOnePass() {
        val book = PlaceBook()
        book.driveBy("a", 1_000.0, t0)
        book.driveBy("a", 1_000.0, t0 + day, heard = false)
        book.driveBy("a", 1_000.0, t0 + day + 5 * 60_000L, heard = false)
        assertEquals(1, book.say("a", north(1_000.0), lon0, t0 + 2 * day).passes)
    }

    @Test
    fun theBookSurvivesBeingWrittenAndRead() {
        val book = PlaceBook()
        for (i in 0..2) book.driveBy("fixed", 1_000.0, t0 + i * day)
        book.driveBy("van", 2_000.0, t0)
        book.driveBy("van", 6_000.0, t0 + day)
        assertTrue(book.changed)
        val text = book.encode()
        assertFalse(book.changed)
        val read = PlaceBook.decode(text)
        assertEquals(2, read.size)
        assertEquals(1, read.places)
        val s = read.say("fixed", north(1_000.0), lon0, t0 + 3 * day)
        assertEquals(Kind.ALWAYS_HERE, s.kind)
        assertEquals(3, s.days)
        assertEquals(2, s.passes)
        assertEquals(Kind.MOVES, read.say("van", north(2_000.0), lon0, t0 + 3 * day).kind)
        assertEquals(text, read.encode())
    }

    @Test
    fun damagedTextLosesOnlyTheDamagedLines() {
        val book = PlaceBook()
        book.driveBy("a", 1_000.0, t0)
        book.driveBy("b", 3_000.0, t0)
        val lines = book.encode().trim().lines().toMutableList()
        lines[1] = lines[1].replace(",", ";")
        lines += "c,not,a,line"
        lines += "d,95.0,-122.0,1,1,0,0,-60,1"
        val read = PlaceBook.decode(lines.joinToString("\n"))
        assertEquals(1, read.size)
        assertEquals(Kind.HERE_BEFORE, read.say("b", north(3_000.0), lon0, t0 + hour).kind)
        assertEquals(0, PlaceBook.decode("something else\n" + lines.drop(1).joinToString("\n")).size)
        assertEquals(0, PlaceBook.decode("").size)
    }

    @Test
    fun tooShortAHearing_orOneWithoutAPosition_keepsNothing() {
        val book = PlaceBook()
        book.onHearing("a", north(1_000.0), lon0, -60, t0)
        book.onHearing("a", north(1_010.0), lon0, -61, t0 + 1_000L)
        book.onCar(north(3_000.0), lon0, t0 + 200_000L, true)
        assertEquals(0, book.size)
        for (i in 0..5) book.onHearing("b", Double.NaN, Double.NaN, -60, t0 + i * 1_000L)
        book.closeAll(t0 + 10_000L)
        assertEquals(0, book.size)
        assertEquals(Kind.NEW, book.onHearing("bad,key", north(1_000.0), lon0, -60, t0).kind)
        assertEquals(0, book.size)
    }

    @Test
    fun theMapGetsOnlyPlacesAlwaysOrSometimesThere() {
        val book = PlaceBook()
        book.driveBy("once", 500.0, t0)
        for (i in 0..1) book.driveBy("always", 1_000.0, t0 + i * day)
        book.driveBy("some", 1_500.0, t0)
        book.driveBy("some", 1_500.0, t0 + day)
        for (i in 2..4) book.driveBy("some", 1_500.0, t0 + i * day, heard = false)
        book.driveBy("van", 2_000.0, t0)
        book.driveBy("van", 9_000.0, t0 + day)
        val near = book.near(north(1_200.0), lon0, 400.0, t0 + 5 * day)
        assertEquals(setOf(Kind.ALWAYS_HERE, Kind.SOMETIMES_HERE), near.map { it.kind }.toSet())
        assertEquals(2, near.size)
        assertTrue(book.near(north(5_000.0), lon0, 400.0, t0 + 5 * day).isEmpty())
    }

    @Test
    fun theBookHoldsNoMoreThanItsLimit_andDropsTheOnesHeardLongestAgo() {
        val book = PlaceBook(PlaceBook.Rules(maxEntries = 3))
        for (i in 0..4) book.driveBy("r$i", 1_000.0 * (i + 1), t0 + i * hour)
        assertEquals(3, book.size)
        assertEquals(Kind.NEW, book.say("r0", north(1_000.0), lon0, t0 + day).kind)
        assertEquals(Kind.HERE_BEFORE, book.say("r4", north(5_000.0), lon0, t0 + 6 * hour).kind)
    }

    @Test
    fun theEndOfADriveTakesEveryHearingAsOver() {
        val book = PlaceBook()
        for (i in 0..4) book.onHearing("a", north(1_000.0 + i), lon0, -60 - i, t0 + i * 1_000L)
        assertEquals(0, book.size)
        book.closeAll(t0 + 6_000L)
        assertEquals(1, book.places)
    }
}
