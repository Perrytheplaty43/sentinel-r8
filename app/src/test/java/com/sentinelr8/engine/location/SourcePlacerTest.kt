package com.sentinelr8.engine.location

import com.sentinelr8.engine.location.SourcePlacer.Kind
import com.sentinelr8.engine.location.SourcePlacer.Movement
import com.sentinelr8.engine.location.SourcePlacer.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Random
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max

class SourcePlacerTest {

    /**
     * A made-up drive. The car starts at a made-up point heading east; a fix is handed to the
     * engine once a second. Made-up sources broadcast every 75 ms and are heard out to about
     * 160 m, with a few decibels of scatter.
     */
    private class Drive(startSpeedMps: Double = 13.4, val placer: SourcePlacer = SourcePlacer(), seed: Long = 5L) {
        class Src(val id: String, val kind: Kind, val lat: Double, val lon: Double)

        var tMs = 0L
        var lat = 40.0
        var lon = -100.0
        var heading = 90.0
        var trueM = 0.0
        val sources = ArrayList<Src>()
        val pins = HashMap<String, SourcePlacer.Pin>()
        private val random = Random(seed)
        private var speed = startSpeedMps

        init { placer.onFix(0L, lat, lon, startSpeedMps) }

        /** A source [alongM] further down the road from where the car is now and [sideM] to its left. */
        fun source(id: String, alongM: Double, sideM: Double = 15.0, kind: Kind = Kind.BLUETOOTH) {
            val onRoad = SourcePlacer.moved(lat, lon, heading, alongM)
            val at = SourcePlacer.moved(onRoad[0], onRoad[1], heading - 90.0, sideM)
            sources += Src(id, kind, at[0], at[1])
        }

        fun go(metres: Double, speedMps: Double = 13.4) {
            speed = speedMps
            val end = trueM + metres
            while (trueM < end) step()
        }

        fun stand(ms: Long) {
            speed = 0.0
            val end = tMs + ms
            while (tMs < end) step()
        }

        private fun step() {
            tMs += STEP_MS
            val d = speed * STEP_MS / 1000.0
            trueM += d
            val p = SourcePlacer.moved(lat, lon, heading, d)
            lat = p[0]; lon = p[1]
            if (tMs % 1000L == 0L) placer.onFix(tMs, lat, lon, speed)
            if (tMs % 75L == 0L) for (s in sources) {
                val dist = max(1.0, SourcePlacer.distanceM(lat, lon, s.lat, s.lon))
                val rssi = (-40.0 - 25.0 * log10(dist) + (random.nextDouble() * 6.0 - 3.0)).toInt()
                if (rssi >= -95) placer.onLook(s.id, s.kind, rssi, tMs)?.let { pins[s.id] = it }
            }
        }

        companion object { const val STEP_MS = 25L }
    }

    /** A car on a straight road east at a steady speed, a fix every second, for hand-placed hearings. */
    private fun straight(placer: SourcePlacer, seconds: Int, speedMps: Double = 20.0, fromS: Int = 0, lat0: Double = 40.0, lon0: Double = -100.0) {
        for (s in fromS..seconds) {
            val p = SourcePlacer.moved(lat0, lon0, 90.0, speedMps * s)
            placer.onFix(s * 1000L, p[0], p[1], speedMps)
        }
    }

    @Test
    fun onePassPlacesTheSourceWithinFiveMetres() {
        val d = Drive()
        d.source("a", alongM = 500.0)
        d.go(900.0)
        assertEquals("heard until 160 m past it, so 240 m after the last hearing the pass is still open", State.LIVE, d.placer.pinOf("a")!!.state)
        d.go(200.0)
        val pin = d.placer.pinOf("a")!!
        assertEquals(500.0, pin.roadM, 5.0)
        assertEquals(State.PASSED, pin.state)
        assertTrue("it is behind the car now", pin.alongM < -350.0 && pin.highM < 0.0)
        assertEquals(Movement.FIRST_PASS, pin.movement)
        // Behind on a straight road: the direction from the car's nose is close to straight back.
        assertTrue(abs(abs(pin.relativeDeg!!) - 180.0) < 5.0)
    }

    @Test
    fun aLongWaitAtARedLightDoesNotDragThePlace() {
        val plain = Drive()
        plain.source("a", alongM = 500.0)
        plain.go(900.0)
        val waited = Drive()
        waited.source("a", alongM = 500.0)
        waited.go(460.0)
        waited.stand(120_000L)
        waited.go(440.0)
        val a = plain.placer.pinOf("a")!!
        val b = waited.placer.pinOf("a")!!
        assertTrue("many more hearings with the wait", b.looks > a.looks + 1000)
        assertEquals(a.roadM, b.roadM, 5.0)
        assertEquals(500.0, b.roadM, 5.0)
    }

    @Test
    fun aLateWifiResultIsPlacedWhereTheCarWasWhenItWasHeard() {
        val placer = SourcePlacer()
        straight(placer, 41, speedMps = 13.4)
        val pin = placer.onLook("w", Kind.WIFI, -75, heardAtMs = 37_000L)!!
        assertEquals(13.4 * 37, pin.roadM, 1.0)
        // The car is 4 seconds further on; the typical lead of a first look at this strength is 10 m.
        assertEquals(13.4 * 37 + 10.0 - 13.4 * 41, pin.alongM, 1.0)
        assertTrue(pin.alongM < -40.0)
    }

    @Test
    fun aHearingBetweenTwoFixesIsPlacedBetweenThem() {
        val placer = SourcePlacer()
        straight(placer, 10)
        assertEquals(20.0 * 4.25, placer.onLook("a", Kind.BLUETOOTH, -70, 4_250L)!!.roadM, 0.01)
        // After the latest fix the car is taken to carry on at its speed.
        assertEquals(20.0 * 10.6, placer.onLook("b", Kind.BLUETOOTH, -70, 10_600L)!!.roadM, 0.01)
    }

    @Test
    fun aHearingWithoutAKnownPositionIsNotPlaced() {
        val placer = SourcePlacer()
        assertNull(placer.onLook("a", Kind.WIFI, -60, 1_000L))
        placer.onFix(10_000L, 40.0, -100.0, 10.0)
        assertNull("before the first fix", placer.onLook("a", Kind.WIFI, -60, 9_000L))
        assertNull("too long after the last fix", placer.onLook("a", Kind.WIFI, -60, 16_000L))
        assertNotNull(placer.onLook("a", Kind.WIFI, -60, 13_000L))
        assertNull(placer.pinOf("never heard"))
    }

    @Test
    fun theFirstLookGivesTheMeasuredRangeAndThePassedOneIsTighter() {
        val placer = SourcePlacer()
        straight(placer, 10)
        val first = placer.onLook("w", Kind.WIFI, -60, 10_000L)!!
        assertEquals(State.LIVE, first.state)
        assertEquals(5.0, first.alongM, 0.01)
        assertEquals(-22.0, first.lowM, 0.01)
        assertEquals(38.0, first.highM, 0.01)
        assertEquals(1, first.places)
        // Just ahead of the car on a straight road: straight in front of the nose.
        assertEquals(0.0, first.relativeDeg!!, 1.0)
        assertEquals(5.0, first.distanceM, 0.5)
        straight(placer, 26, fromS = 11)
        val later = placer.pinOf("w")!!
        assertEquals(State.PASSED, later.state)
        assertEquals(200.0, later.roadM, 0.01)
        assertEquals(200.0 + 1 - 520.0, later.alongM, 0.01)
        assertEquals(200.0 - 27 - 520.0, later.lowM, 0.01)
        assertEquals(200.0 + 23 - 520.0, later.highM, 0.01)
    }

    @Test
    fun everyRangeHoldsItsOwnMiddle() {
        for (kind in Kind.values()) for (places in 1..6) for (looks in 1..6) for (rssi in listOf(-60, -75, -85, -95))
            for (falling in listOf(false, true)) for (passed in listOf(false, true)) {
                val r = SourcePlacer.rangeFor(kind, places, looks, rssi, falling, passed)
                assertTrue("$kind $places $looks $rssi $falling $passed", r.lowM < r.middleM && r.middleM < r.highM)
            }
    }

    @Test
    fun metAgainAtTheSamePlaceFurtherOffOrFarAway() {
        val placer = SourcePlacer()
        // 2.5 km east, then back the same road.
        var t = 0L
        var lat = 40.0
        var lon = -100.0
        fun leg(heading: Double, metres: Int) {
            for (i in 1..metres / 20) {
                val p = SourcePlacer.moved(lat, lon, heading, 20.0)
                lat = p[0]; lon = p[1]; t += 1000L
                placer.onFix(t, lat, lon, 20.0)
            }
        }
        placer.onFix(0L, lat, lon, 20.0)
        leg(90.0, 400)
        placer.onLook("same", Kind.WIFI, -70, t)
        placer.onLook("near", Kind.WIFI, -70, t)
        leg(90.0, 300)
        placer.onLook("far", Kind.WIFI, -70, t)
        assertEquals(Movement.FIRST_PASS, placer.pinOf("far")!!.movement)
        leg(90.0, 1800)
        leg(270.0, 1500)                                   // now 1,000 m from the start, heading back
        placer.onLook("near", Kind.WIFI, -70, t)             // 600 m from where it was first heard
        leg(270.0, 580)                                    // 420 m from the start
        val same = placer.onLook("same", Kind.WIFI, -70, t)!!
        val far = placer.onLook("far", Kind.WIFI, -70, t)!!   // first heard 700 m from the start
        assertEquals(Movement.SAME_PLACE, same.movement)
        assertEquals(20.0, same.fromLastPlaceM!!, 2.0)
        assertEquals(1, same.earlierPasses)
        assertTrue(same.sinceLastMs!! > 100_000L)
        assertEquals(Movement.UNSURE, placer.pinOf("near")!!.movement)
        assertEquals(600.0, placer.pinOf("near")!!.fromLastPlaceM!!, 2.0)
        assertEquals(Movement.UNSURE, far.movement)
        assertEquals(280.0, far.fromLastPlaceM!!, 2.0)
        // A third meeting 2 km from the first: no standing source does that.
        val placer2 = SourcePlacer()
        straight(placer2, 10)
        placer2.onLook("v", Kind.WIFI, -70, 10_000L)
        straight(placer2, 110, fromS = 11)
        val again = placer2.onLook("v", Kind.WIFI, -70, 110_000L)!!
        assertEquals(Movement.MOVED, again.movement)
        assertEquals(2000.0, again.fromLastPlaceM!!, 5.0)
        // Once known to move, it stays so even when it is next met close by.
        straight(placer2, 130, fromS = 111)
        assertEquals(Movement.MOVED, placer2.onLook("v", Kind.WIFI, -70, 130_000L)!!.movement)
        // A hearing from before the stretch of road the engine still remembers is not placed.
        straight(placer2, 400, fromS = 131)
        assertNull(placer2.onLook("old", Kind.WIFI, -70, 20_000L))
        assertEquals(3, placer2.passesOf("v").size)
        assertTrue(placer2.passesOf("v").take(2).all { it.closed } && !placer2.passesOf("v").last().closed)
    }

    @Test
    fun aSourcePassedCloselyIsDrawnWhereItWasAsSoonAsItIsHeardAgain() {
        val d = Drive()
        d.source("a", alongM = 500.0, sideM = 10.0, kind = Kind.WIFI)
        d.go(1200.0)
        val first = d.placer.pinOf("a")!!
        assertEquals(State.PASSED, first.state)
        assertFalse("nothing to remember on a first pass", first.remembered)
        // Back the same road. The source is heard again from about 160 m; stop 140 m short of it.
        d.heading = 270.0
        d.go(560.0)
        val back = d.placer.pinOf("a")!!
        assertTrue("heard again before the car has reached it: drawn where it was", back.remembered)
        assertEquals("140 m ahead, where this pass's own few hearings would say it is at the car", 140.0, back.alongM, 12.0)
        assertEquals(140.0, back.distanceM, 12.0)
        assertTrue("straight ahead", abs(back.relativeDeg!!) < 8.0)
        assertTrue("the remembered place lies on the road the car drove", abs(back.acrossM) < 8.0)
        assertEquals("the range of a remembered place", -32.0, back.lowM - back.alongM, 0.01)
        assertEquals(32.0, back.highM - back.alongM, 0.01)
        assertEquals(State.LIVE, back.state)
        assertTrue("remembered from the pass a minute or two ago", back.sinceLastMs!! in 30_000L..300_000L)
        // Driven past it: still the remembered place until the pass is over, now behind the car.
        d.go(240.0)
        val past = d.placer.pinOf("a")!!
        assertTrue(past.remembered)
        assertEquals(-100.0, past.alongM, 12.0)
        // Once the pass is over (300 m beyond the last hearing, which reaches some 220 m) the place is this pass's own again, and the two passes agree.
        d.go(500.0)
        val done = d.placer.pinOf("a")!!
        assertFalse(done.remembered)
        assertEquals(State.PASSED, done.state)
        assertEquals(Movement.SAME_PLACE, done.movement)
        assertEquals(0.0, done.acrossM, 0.0)
    }

    /** East along a straight road to [toM], a fix every 20 m, hearing [id] at [level] of each place it is given one for. */
    private class Road(val placer: SourcePlacer = SourcePlacer()) {
        var t = 0L
        var eastM = 0.0
        init { placer.onFix(0L, 40.0, -100.0, 20.0) }
        fun to(targetM: Double, hear: (Double) -> Unit = {}) {
            val step = if (targetM >= eastM) 20.0 else -20.0
            while (abs(targetM - eastM) > 1.0) {
                eastM += step
                t += 1000L
                val p = SourcePlacer.moved(40.0, -100.0, 90.0, eastM)
                placer.onFix(t, p[0], p[1], 20.0)
                hear(eastM)
            }
        }
        /** A pass of a source standing at 500 m: heard from [reachM] either side of it, [top] at its strongest. */
        fun pass(id: String, top: Int = -55, reachM: Double = 150.0): (Double) -> Unit = { at ->
            val off = abs(at - 500.0)
            if (off <= reachM) placer.onLook(id, Kind.WIFI, top - (off / 6.0).toInt(), t)
        }
    }

    @Test
    fun aRememberedPlaceIsNotUsedWhereTheSourceCouldNotBeHeardBeforeNorAgainstAStrongHearingElsewhere() {
        val r = Road()
        r.to(1500.0) { at -> r.pass("far")(at); r.pass("strong")(at); r.pass("weak")(at); r.pass("faint first", top = -84)(at) }
        // Coming back. At 900 m the place of "far" is 400 m off: further than one and a half times the 150 m it was heard from, plus 100 m.
        r.to(900.0)
        val far = r.placer.onLook("far", Kind.WIFI, -88, r.t)!!
        assertFalse("heard from where it could not be heard before: it is not where it was", far.remembered)
        assertTrue("so it is drawn at the car, as any source just heard", abs(far.alongM) < 30.0)
        // At 700 m the place is 200 m ahead and within reach.
        r.to(700.0)
        val weak = r.placer.onLook("weak", Kind.WIFI, -88, r.t)!!
        assertTrue(weak.remembered)
        assertEquals(200.0, weak.alongM, 8.0)
        assertTrue("once the car is near enough, the memory is used for the other one too", r.placer.onLook("far", Kind.WIFI, -88, r.t)!!.remembered)
        // A hearing as strong as a source beside the car, 200 m from the remembered place: the source has moved.
        val strong = r.placer.onLook("strong", Kind.WIFI, -50, r.t)!!
        assertFalse(strong.remembered)
        assertTrue(abs(strong.alongM) < 30.0)
        // A pass that never came close leaves nothing to remember.
        assertFalse(r.placer.onLook("faint first", Kind.WIFI, -88, r.t)!!.remembered)
    }

    @Test
    fun aSourceThatHasMovedIsNeverDrawnFromMemory() {
        val r = Road()
        r.to(2500.0) { at -> r.pass("v", top = -55)(at) }
        // Met again two kilometres on: no standing source does that.
        assertEquals(Movement.MOVED, r.placer.onLook("v", Kind.WIFI, -70, r.t)!!.movement)
        // Back near where it was first passed: its first place is not offered again.
        r.to(700.0)
        val again = r.placer.onLook("v", Kind.WIFI, -88, r.t)!!
        assertFalse(again.remembered)
        assertEquals(Movement.MOVED, again.movement)
    }

    @Test
    fun afterATurnRoundASourceJustPassedIsAheadOfTheCarAgain() {
        val d = Drive()
        d.source("near", alongM = 500.0, sideM = 10.0, kind = Kind.WIFI)
        d.source("far", alongM = 250.0, sideM = 10.0, kind = Kind.WIFI)
        d.go(620.0)
        // 120 m past "near" and still hearing it; "far" was last heard some 210 m back. Neither pass has ended.
        assertEquals(1, d.placer.passesOf("near").size)
        assertEquals(1, d.placer.passesOf("far").size)
        d.heading = 270.0
        d.go(70.0)
        // The car is at 550 m, driving back: "near" is 50 m ahead of it and "far" 300 m ahead.
        val near = d.placer.pinOf("near")!!
        assertEquals("the part before the turn is a finished pass, what is heard since is a new one", 2, d.placer.passesOf("near").size)
        assertTrue("and the finished pass, passed closely and through, is remembered", near.remembered)
        assertEquals("ahead again, where metres driven alone would say 190 m behind", 50.0, near.alongM, 12.0)
        assertTrue(abs(near.relativeDeg!!) < 12.0)
        val far = d.placer.pinOf("far")!!
        assertEquals("not heard since the turn: its one pass stands", 1, d.placer.passesOf("far").size)
        assertEquals("but it is drawn by its place, 300 m ahead, not 440 m behind", 300.0, far.alongM, 12.0)
        assertTrue(abs(far.relativeDeg!!) < 8.0)
        assertTrue("its range lies round that place", far.lowM < far.alongM && far.alongM < far.highM && far.highM - far.lowM < 80.0)
        // Driving on, "far" is heard again: that begins a new pass, drawn where the pass before the turn put it.
        d.go(130.0)
        val again = d.placer.pinOf("far")!!
        assertEquals(2, d.placer.passesOf("far").size)
        assertTrue(again.remembered)
        assertEquals("the car is at 420 m: 170 m ahead", 170.0, again.alongM, 12.0)
    }

    @Test
    fun aPassThatWasNotCloseIsRememberedTooWithAWiderRange() {
        val r = Road()
        r.to(1500.0) { at -> r.pass("fair", top = -76)(at); r.pass("close", top = -55)(at); r.pass("both", top = -55)(at) }
        r.to(700.0)
        // Passed at -76: not close, but a clear rise and fall. Its place is kept, with the range measured for such a pass.
        val fair = r.placer.onLook("fair", Kind.WIFI, -88, r.t)!!
        assertTrue("a pass of -76 is remembered", fair.remembered)
        assertEquals(200.0, fair.alongM, 8.0)
        assertEquals("40 m either way for a place kept from a weaker pass", -40.0, fair.lowM - fair.alongM, 0.01)
        assertEquals(40.0, fair.highM - fair.alongM, 0.01)
        // Passed at -55: the range it always had.
        val close = r.placer.onLook("close", Kind.WIFI, -88, r.t)!!
        assertTrue(close.remembered)
        assertEquals(-32.0, close.lowM - close.alongM, 0.01)
        assertEquals(32.0, close.highM - close.alongM, 0.01)
        // A second pass of "both" on the way back, this time weak and placed 40 m off; then a third hearing on a later lap.
        r.to(200.0) { at -> val off = abs(at - 540.0); if (off <= 150.0) r.placer.onLook("both", Kind.WIFI, -76 - (off / 6.0).toInt(), r.t) }
        r.to(-400.0)
        r.to(300.0)
        val both = r.placer.onLook("both", Kind.WIFI, -88, r.t)!!
        assertTrue(both.remembered)
        assertEquals("a close pass and a weaker one that agree: the close one gives the place, 200 m ahead, not 220", 200.0, both.alongM, 8.0)
        assertEquals("and its range", 32.0, both.highM - both.alongM, 0.01)
    }

    @Test
    fun aPlaceAheadOfTheNoseIsDrawnAheadWhateverTheMetresDrivenSay() {
        // East for 400 m past a source at 200 m, then round by a road 60 m to the north and back west: too far from the first
        // road for the turn-round rule, which wants the car within 25 m of where it drove before.
        val placer = SourcePlacer()
        var t = 0L
        var lat = 40.0
        var lon = -100.0
        fun leg(heading: Double, metres: Int, hear: (Int) -> Unit = {}) {
            for (m in 20..metres step 20) {
                val p = SourcePlacer.moved(lat, lon, heading, 20.0)
                lat = p[0]; lon = p[1]; t += 1000L
                placer.onFix(t, lat, lon, 20.0, heading)
                hear(m)
            }
        }
        placer.onFix(0L, lat, lon, 20.0, 90.0)
        leg(90.0, 400) { m -> val off = abs(m - 200); if (off <= 120) placer.onLook("a", Kind.WIFI, -55 - off / 6, t) }
        val east = placer.pinOf("a")!!
        assertEquals("200 m behind on the way east", -200.0, east.alongM, 25.0)
        leg(0.0, 60)
        leg(270.0, 60)
        // 520 m driven; by metres driven the source is 320 m behind. On the ground it is 140 m ahead and 60 m to the left.
        val back = placer.pinOf("a")!!
        assertEquals("the turn-round rule has not cut the pass", 1, placer.passesOf("a").size)
        assertFalse(back.remembered)
        assertEquals("drawn by its place: ahead", 140.0, back.alongM, 25.0)
        assertTrue("to the front left", back.relativeDeg!! in -40.0..-10.0)
        assertTrue("with its range round that place", back.lowM < back.alongM && back.alongM < back.highM)
        // Once the car is past it the place is behind again, and metres driven and the place agree on that.
        leg(270.0, 300)
        assertTrue(placer.pinOf("a")!!.alongM < -100.0)
    }

    @Test
    fun aSlowBendWhereThePositionStandsStillIsNotATurnRoundWhenThePhoneReportsItsCourse() {
        // East, then a slow right-angled bend to the south. For five seconds in the bend the position does not move
        // while the speed says 4 m/s; then it jumps to where the car is. Worked out from positions, the direction of
        // travel swings right round; the course the phone reports does not.
        fun drive(withCourse: Boolean): SourcePlacer {
            val placer = SourcePlacer()
            var t = 0L
            var lat = 40.0
            var lon = -100.0
            fun fix(speed: Double, course: Double) { t += 1000L; placer.onFix(t, lat, lon, speed, if (withCourse) course else null) }
            fun move(heading: Double, metres: Double) { val p = SourcePlacer.moved(lat, lon, heading, metres); lat = p[0]; lon = p[1] }
            placer.onFix(0L, lat, lon, 15.0, if (withCourse) 90.0 else null)
            for (i in 1..20) { move(90.0, 15.0); fix(15.0, 90.0); placer.onLook("a", Kind.WIFI, -60, t) }
            // Into the bend: the true car creeps on, the reported position falls back towards where it was 40 m ago and stays.
            move(270.0, 30.0)
            for (i in 1..12) { fix(4.0, 135.0); placer.onLook("a", Kind.WIFI, -60, t) }
            // Out of it: the position catches up, south of the bend.
            move(90.0, 30.0); move(180.0, 48.0)
            for (i in 1..10) { move(180.0, 15.0); fix(15.0, 180.0); placer.onLook("a", Kind.WIFI, -60, t) }
            return placer
        }
        assertEquals("from positions alone the stall reads as a turn-round and cuts the pass in two", 2, drive(withCourse = false).passesOf("a").size)
        assertEquals("with the reported course it is one pass", 1, drive(withCourse = true).passesOf("a").size)
    }

    @Test
    fun aRealTurnRoundIsStillFoundFromTheReportedCourse() {
        val placer = SourcePlacer()
        var t = 0L
        var lat = 40.0
        var lon = -100.0
        fun leg(heading: Double, metres: Int, speed: Double = 20.0) {
            for (m in 1..(metres / speed.toInt())) {
                val p = SourcePlacer.moved(lat, lon, heading, speed)
                lat = p[0]; lon = p[1]; t += 1000L
                placer.onFix(t, lat, lon, speed, heading)
                placer.onLook("a", Kind.WIFI, -60, t)
            }
        }
        placer.onFix(0L, lat, lon, 20.0, 90.0)
        leg(90.0, 400)
        assertEquals(1, placer.passesOf("a").size)
        assertEquals("no turn-round on a straight road", 0, placer.turnRounds)
        leg(270.0, 100)
        assertEquals("back along the same road: the pass is cut at the turn", 2, placer.passesOf("a").size)
        assertEquals("and the turn-round is counted, for the developer's screen", 1, placer.turnRounds)
        assertTrue(placer.lastTurnAtMs > 0L)
        leg(270.0, 200)
        assertEquals("the same turn-round is not counted again further down the road", 1, placer.turnRounds)
    }

    @Test
    fun aCornerOrASecondLapIsNotATurnRound() {
        // A right-angled corner.
        val d = Drive()
        d.source("a", alongM = 480.0, sideM = 10.0, kind = Kind.WIFI)
        d.go(500.0)
        d.heading = 0.0
        d.go(120.0)
        assertEquals(1, d.placer.passesOf("a").size)
        // Round a block and over the same road a second time, in the same direction.
        val b = Drive()
        b.source("b", alongM = 60.0, sideM = 10.0, kind = Kind.WIFI)
        for (lap in 1..2) for (h in listOf(90.0, 180.0, 270.0, 0.0)) { b.heading = h; b.go(120.0) }
        assertEquals("heard all the way round a small block: one pass, never cut", 1, b.placer.passesOf("b").size)
    }

    @Test
    fun heardWithoutABreakOverALongRoadTravelsWithTheCar() {
        val placer = SourcePlacer()
        straight(placer, 100)
        var last: SourcePlacer.Pin? = null
        for (s in 1..44) last = placer.onLook("r", Kind.BLUETOOTH, -60, s * 1000L)
        assertEquals("880 m so far: still treated as a source by the road", Movement.FIRST_PASS, last!!.movement)
        for (s in 45..60) last = placer.onLook("r", Kind.BLUETOOTH, -60, s * 1000L)
        assertEquals(Movement.WITH_CAR, last!!.movement)
        assertEquals(0.0, last!!.alongM, 0.0)
        // Silent for 400 m and then heard again: it is known to travel, so it is not placed as standing.
        val again = placer.onLook("r", Kind.BLUETOOTH, -60, 80_000L)!!
        assertEquals(Movement.MOVED, again.movement)
        assertTrue(placer.passesOf("r").first().withCar)
    }

    @Test
    fun aListeningBoxHearsAStandingSourceOverMoreThanAThousandMetresAndItKeepsItsPlace() {
        // The same hearings, once from a phone and once from a listening box, which hears a standing source for a mile or more.
        fun movementAfter(metres: Int, dense: Boolean): Movement {
            val placer = SourcePlacer()
            var last: SourcePlacer.Pin? = null
            for (s in 0..metres / 20) {
                val p = SourcePlacer.moved(40.0, -100.0, 90.0, 20.0 * s)
                placer.onFix(s * 1000L, p[0], p[1], 20.0)
                if (s > 0) last = placer.onLook("r", Kind.WIFI, -80, s * 1000L, dense)
            }
            return last!!.movement
        }
        assertEquals("a phone: 1,400 m without a break travels with the car", Movement.WITH_CAR, movementAfter(1_400, dense = false))
        assertEquals("a listening box: 1,400 m is an ordinary standing source", Movement.FIRST_PASS, movementAfter(1_400, dense = true))
        assertEquals("and so are 3,000 m", Movement.FIRST_PASS, movementAfter(3_000, dense = true))
        assertEquals("beyond two miles it travels with the car", Movement.WITH_CAR, movementAfter(3_400, dense = true))
    }

    @Test
    fun afterATurnThePinIsOnTheRightSideOfTheCar() {
        val d = Drive()
        d.source("a", alongM = 400.0, kind = Kind.WIFI)
        d.go(500.0)
        d.heading = 180.0
        d.go(200.0)
        val pin = d.placer.pinOf("a")!!
        // The car heads south; the source is 100 m west and 200 m north of it: behind, on the right.
        assertEquals(400.0, pin.roadM, 5.0)
        assertEquals(224.0, pin.distanceM, 8.0)
        assertTrue("was ${pin.relativeDeg}", pin.relativeDeg!! in 145.0..162.0)
        assertTrue(pin.bearingDeg in 325.0..342.0)
        assertEquals(-300.0, pin.alongM, 8.0)
    }

    @Test
    fun aParkedCarHearsFromOnePlaceOnly() {
        val d = Drive(startSpeedMps = 0.0)
        d.source("a", alongM = 10.0)
        d.stand(600_000L)
        val pin = d.placer.pinOf("a")!!
        assertEquals(1, pin.places)
        assertTrue(pin.looks > 5000)
        assertEquals(State.LIVE, pin.state)
        assertNull("the car has not moved, so it has no direction yet", pin.relativeDeg)
        assertEquals(0.0, d.placer.drivenM, 0.0)
        assertTrue("an hour of standing must not grow the memory", d.placer.trackSize <= 3)
    }

    @Test
    fun memoryStaysBounded() {
        val placer = SourcePlacer(SourcePlacer.Config(maxSources = 100))
        straight(placer, 3_600, speedMps = 30.0)
        assertTrue("was ${placer.trackSize}", placer.trackSize < 200)
        for (i in 0 until 5_000) placer.onLook("id$i", Kind.WIFI, -70, 3_600_000L)
        assertEquals(100, placer.sourceCount)
        assertNull(placer.pinOf("id0"))
        assertNotNull(placer.pinOf("id4999"))
        val few = SourcePlacer(SourcePlacer.Config(keepPasses = 2))
        straight(few, 400)
        for (s in 0..400 step 20) few.onLook("a", Kind.WIFI, -70, s * 1000L)
        assertEquals(3, few.passesOf("a").size)
        few.clear()
        assertEquals(0, few.sourceCount)
        assertEquals(0.0, few.drivenM, 0.0)
    }

    @Test
    fun fixesOutOfOrderAreIgnoredAndAGapIsBridgedByDistance() {
        val placer = SourcePlacer()
        placer.onFix(5_000L, 40.0, -100.0, 10.0)
        placer.onFix(6_000L, 40.0, -99.9999, 10.0)
        val before = placer.drivenM
        placer.onFix(5_500L, 41.0, -100.0, 30.0)
        assertEquals(before, placer.drivenM, 0.0)
        // No fix for a minute (a tunnel): the road in between is taken as the straight line.
        val p = SourcePlacer.moved(40.0, -99.9999, 90.0, 700.0)
        placer.onFix(66_000L, p[0], p[1], 12.0)
        assertEquals(before + 700.0, placer.drivenM, 1.0)
    }

    @Test
    fun theListShowsWhatIsNearNearestFirst() {
        val placer = SourcePlacer()
        straight(placer, 10)
        placer.onLook("old", Kind.WIFI, -70, 2_000L)
        straight(placer, 30, fromS = 11)
        placer.onLook("behind", Kind.WIFI, -70, 24_000L)
        placer.onLook("here", Kind.BLUETOOTH, -60, 30_000L)
        assertEquals(listOf("here", "behind"), placer.pins().map { it.id })
    }

    @Test
    fun twoRadiosOfOneBoxShareAName() {
        assertEquals(SourcePlacer.boxKey("00:11:22:33:44:50"), SourcePlacer.boxKey(" 00:11:22:33:44:54 "))
        assertEquals(SourcePlacer.boxKey("00:11:22:33:44:5a"), SourcePlacer.boxKey("00:11:22:33:44:5F"))
        assertTrue(SourcePlacer.boxKey("00:11:22:33:44:50") != SourcePlacer.boxKey("00:11:22:33:45:50"))
    }

    /**
     * Replay of the owner's recorded drive of 24 December 2026, three laps of one loop. The
     * recording is private and is not in the repository: set SENTINEL_PLACE_REPLAY to its path to
     * run this. Rows, in time order: `N,metres` the length of the loop; `X,prefix` the addresses
     * of the box that matched the router rule; `F,timeMs,lat,lon,speedMps,lap,metresAlongLoop` a
     * fix (lap 0: not on a lap); `W,arrivedMs,address,rssi,heardMs,half` a Wi-Fi hearing;
     * `B,timeMs,address,rssi,half,ridesInCar` a Bluetooth hearing.
     *
     * A source's true place is not known. The check is the one of the measurement: a standing
     * source's place from one lap against its place from the other laps.
     */
    @Test
    fun replayOfTheRecordedDrive() {
        val path = System.getenv("SENTINEL_PLACE_REPLAY")
        assumeTrue("no private recording configured", !path.isNullOrBlank() && File(path!!).isFile)
        val placer = SourcePlacer(SourcePlacer.Config(keepPasses = 1_000, maxSources = 1_000_000))
        val box = SourcePlacer(SourcePlacer.Config(keepPasses = 1_000))
        val boxPrefixes = ArrayList<String>()
        var loopM = 0.0
        // The engine's own metre count against lap and metres along the loop, for grading only.
        val fixOdo = ArrayList<Double>()
        val fixLap = ArrayList<Int>()
        val fixS = ArrayList<Double>()
        class Snap(val pass: Int, val group: String, val raw: Double, val low: Double, val high: Double)
        val snaps = HashMap<String, ArrayList<Snap>>()
        val passNo = HashMap<String, Int>()
        val kindOf = LinkedHashMap<String, Kind>()
        val riders = HashSet<String>()
        fun strength(rssi: Int) = if (rssi >= -70) "strong" else if (rssi >= -80) "medium" else if (rssi >= -88) "weak" else "faint"
        fun note(id: String, kind: Kind, pin: SourcePlacer.Pin?) {
            pin ?: return
            kindOf.putIfAbsent(id, kind)
            if (pin.looks == 1) passNo[id] = (passNo[id] ?: -1) + 1
            if (pin.movement == Movement.WITH_CAR) return
            if (kind == Kind.BLUETOOTH && pin.looks > 12 && pin.looks % 4 != 0) return
            val group = if (kind == Kind.WIFI) "router, being heard, " + (if (pin.places == 1) "1 place, ${strength(pin.strongestRssi)}" else if (pin.places == 2) "2 places" else "3+ places")
            else "Bluetooth, being heard, " + (if (pin.looks == 1) "first look" else if (pin.places == 1) "1 place" else if (pin.places <= 3) "2-3 places" else "4+ places")
            snaps.getOrPut(id) { ArrayList() } += Snap(passNo[id]!!, group, pin.roadM, pin.lowM + placer.drivenM - pin.roadM, pin.highM + placer.drivenM - pin.roadM)
        }
        File(path).forEachLine { line ->
            val f = line.split(',')
            when (f[0]) {
                "N" -> loopM = f[1].toDouble()
                "X" -> boxPrefixes += f[1]
                "F" -> {
                    placer.onFix(f[1].toLong(), f[2].toDouble(), f[3].toDouble(), f[4].toDouble())
                    box.onFix(f[1].toLong(), f[2].toDouble(), f[3].toDouble(), f[4].toDouble())
                    fixOdo += placer.drivenM; fixLap += f[5].toInt(); fixS += f[6].toDouble()
                }
                "W" -> {
                    note(f[2], Kind.WIFI, placer.onLook(f[2], Kind.WIFI, f[3].toInt(), f[4].toLong()))
                    if (boxPrefixes.any { f[2].startsWith(it) }) box.onLook("box", Kind.WIFI, f[3].toInt(), f[4].toLong())
                }
                "B" -> {
                    if (f[5] == "1") riders += f[2]
                    note(f[2], Kind.BLUETOOTH, placer.onLook(f[2], Kind.BLUETOOTH, f[3].toInt(), f[1].toLong()))
                }
            }
        }
        assertTrue(loopM > 0.0 && fixOdo.size > 100)

        class At(val lap: Int, val s: Double)
        fun at(odo: Double): At {
            var lo = 0
            var hi = fixOdo.size - 1
            while (lo < hi) { val mid = (lo + hi) ushr 1; if (fixOdo[mid] < odo) lo = mid + 1 else hi = mid }
            val i = lo.coerceIn(1, fixOdo.size - 1)
            val a = fixOdo[i - 1]
            val b = fixOdo[i]
            val f = if (b > a) ((odo - a) / (b - a)).coerceIn(0.0, 1.0) else 0.0
            val near = if (f < 0.5) i - 1 else i
            val s = if (abs(fixS[i] - fixS[i - 1]) > 1_000.0) fixS[near] else fixS[i - 1] + f * (fixS[i] - fixS[i - 1])
            return At(fixLap[near], s)
        }
        fun signed(a: Double, b: Double): Double {
            val d = a - b
            return if (d > loopM / 2) d - loopM else if (d < -loopM / 2) d + loopM else d
        }
        fun List<Double>.cut(q: Double) = sorted()[minOf(size - 1, (q * size).toInt())]

        class Placed(val index: Int, val pass: SourcePlacer.Pass, val lap: Int, val s: Double) { val span get() = pass.toRoadM - pass.fromRoadM }
        val inside = LinkedHashMap<String, IntArray>()
        fun tally(group: String, ok: Boolean) { val c = inside.getOrPut(group) { IntArray(2) }; c[1]++; if (ok) c[0]++ }
        val agreeWifi = ArrayList<Double>()
        val agreeBluetooth = ArrayList<Double>()
        val verdicts = LinkedHashMap<Movement, Int>()
        var routersMetTwice = 0
        for ((id, kind) in kindOf) {
            val placed = placer.passesOf(id).mapIndexedNotNull { i, p ->
                if (p.withCar || p.places == 0) null
                else Placed(i, p, at(p.fromRoadM).lap.let { if (it == at(p.toRoadM).lap) it else 0 }, at(p.roadM).s)
            }
            if (kind == Kind.WIFI && placed.size >= 2) {
                routersMetTwice++
                verdicts.merge(placer.pinOf(id)!!.movement, 1, Int::plus)
            }
            if (kind == Kind.BLUETOOTH && id in riders) continue
            val good = placed.filter { it.lap != 0 && (kind == Kind.WIFI || it.lap >= 2) }
            for (c in good) {
                if (c.span > (if (kind == Kind.WIFI) 310.0 else 150.0)) continue
                val others = good.filter {
                    it !== c && it.lap != c.lap && abs(signed(it.s, c.s)) <= 300.0 &&
                        (if (kind == Kind.WIFI) it.span <= 310.0 else it.pass.looks >= 4 && it.span <= 150.0)
                }
                if (others.isEmpty()) continue
                val ref = c.s + others.sumOf { it.pass.weight * signed(it.s, c.s) } / others.sumOf { it.pass.weight }
                for (sn in snaps[id].orEmpty()) if (sn.pass == c.index) {
                    val off = signed(ref, at(sn.raw).s)
                    tally(sn.group, off >= sn.low && off <= sn.high)
                }
                val off = signed(ref, c.s)
                val group = if (kind == Kind.WIFI) "router, after the pass, " + (if (c.pass.places == 1) "1 place, ${strength(c.pass.strongestRssi)}" else if (c.pass.places == 2) "2 places" else "3+ places")
                else "Bluetooth, after the pass, " + (if (c.pass.places == 1) "1 place" else if (c.pass.places <= 3) "2-3 places" else "4+ places")
                tally(group, off >= c.pass.lowM && off <= c.pass.highM)
                for (o in others) if (o.lap > c.lap) {
                    if (kind == Kind.WIFI) agreeWifi += abs(signed(o.s, c.s)) else if (c.pass.looks >= 4) agreeBluetooth += abs(signed(o.s, c.s))
                }
            }
        }

        println("Placing engine, replay of the recorded drive: ${kindOf.size} sources, ${"%.0f".format(placer.drivenM)} m driven")
        println("  the same router placed from two laps: ${agreeWifi.size} pairs, half within ${"%.0f".format(agreeWifi.cut(0.5))} m, 9 in 10 within ${"%.0f".format(agreeWifi.cut(0.9))} m")
        println("  the same Bluetooth device, laps two and three: ${agreeBluetooth.size} pairs, half within ${"%.0f".format(agreeBluetooth.cut(0.5))} m, 9 in 10 within ${"%.0f".format(agreeBluetooth.cut(0.9))} m")
        var okAll = 0
        var nAll = 0
        for ((group, c) in inside.toSortedMap()) {
            println("  inside the stated range: %-44s %5d of %5d  %3.0f%%".format(group, c[0], c[1], 100.0 * c[0] / c[1]))
            okAll += c[0]; nAll += c[1]
        }
        val share = okAll.toDouble() / nAll
        println("  inside the stated range, all together: $okAll of $nAll, ${"%.1f".format(100 * share)}%")
        println("  routers met on two or more passes: $routersMetTwice, called $verdicts")
        val riderVerdicts = riders.map { placer.pinOf(it)?.movement }
        println("  the ${riders.size} devices known to ride in the car are called $riderVerdicts")
        val boxPasses = box.passesOf("box")
        println("  the box that matched the router rule: ${boxPasses.size} passes, called ${box.pinOf("box")?.movement}, " +
            "this pass ${box.pinOf("box")?.fromLastPlaceM?.let { "%.0f".format(it) }} m from the one before, strongest hearings ${boxPasses.map { it.strongestRssi }}, " +
            "places heard from ${boxPasses.map { it.places }}")

        assertTrue("router: half within 20 m", agreeWifi.cut(0.5) <= 20.0)
        assertTrue("router: 9 in 10 within 60 m", agreeWifi.cut(0.9) <= 60.0)
        assertTrue("Bluetooth: half within 8 m", agreeBluetooth.cut(0.5) <= 8.0)
        assertTrue("Bluetooth: 9 in 10 within 25 m", agreeBluetooth.cut(0.9) <= 25.0)
        assertTrue("ranges hold in 75 to 85% of cases, was $share", share in 0.75..0.85)
        for ((group, c) in inside) if (c[1] >= 200) assertTrue("$group: ${c[0]} of ${c[1]}", c[0].toDouble() / c[1] >= 0.70)
        assertEquals("no standing router is called moved", 0, verdicts[Movement.MOVED] ?: 0)
        assertTrue("at least 85% of routers met twice are at the same place", (verdicts[Movement.SAME_PLACE] ?: 0) >= 0.85 * routersMetTwice)
        assertTrue("every device that rides in the car is caught", riderVerdicts.all { it == Movement.MOVED || it == Movement.WITH_CAR })
    }
}
