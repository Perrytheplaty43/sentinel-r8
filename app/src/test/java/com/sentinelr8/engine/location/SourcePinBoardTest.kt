package com.sentinelr8.engine.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.hypot

class SourcePinBoardTest {

    /**
     * A made-up street running east and west through a made-up point. The transmitter stands at
     * the point, [sideM] to the north of the street. A position fix comes once a second and a
     * Wi-Fi scan every three seconds; the transmitter is heard out to 150 m.
     *
     * The made-up transmitter reads -30 at no distance at all, far quieter than a real phone held
     * against another, and some tests mark it from 20 m away. So this street's board accepts a
     * mark down to -55; the real limit has its own test below. Its hearings carry the time they
     * were really heard, so the board's allowance for a late stamp is switched off; that has its
     * own test too.
     */
    private class Street(
        val board: SourcePinBoard = SourcePinBoard(config = SourcePinBoard.Config(markMinRssi = -55, wifiStampLateMs = 0L)),
        val sideM: Double = 0.0
    ) {
        var tMs = 0L
        var x = 0.0
        var heading = 90.0
        var accuracyM = 3.0
        val address = "00:11:22:33:44:50"
        val saved = ArrayList<Int>()
        var farEnough = 0
        val marks = ArrayList<SourcePinBoard.Mark>()

        init {
            board.onPassSaved = { _, n -> saved += n }
            board.onFarEnough = { farEnough++ }
            board.onMark = { marks += it }
        }

        private fun place(): DoubleArray = SourcePlacer.moved(40.0, -100.0, 90.0, x)

        fun step(speedMps: Double, hear: Boolean = true) {
            tMs += 1000L
            x += if (heading == 90.0) speedMps else -speedMps
            val p = place()
            board.onFix(tMs, p[0], p[1], speedMps, heading, accuracyM)
            if (hear && tMs % 3000L == 0L) {
                val d = kotlin.math.hypot(x, sideM)
                if (d <= 150.0) board.onWifi(address, "\"test\"", (-30 - d / 3.0).toInt(), tMs, tMs)
            }
        }

        fun stand(seconds: Int, hear: Boolean = true) = repeat(seconds) { step(0.0, hear) }

        /** Drives on at 20 m/s until the car is at [toX]; the last second covers what is left. */
        fun drive(toX: Double) {
            heading = if (toX > x) 90.0 else 270.0
            while (abs(toX - x) > 0.5) step(minOf(20.0, abs(toX - x)))
        }

        fun snap(alerts: List<SourcePinBoard.Alert> = emptyList()) = board.snapshot(tMs, alerts)
    }

    @Test
    fun aMarkNeedsAStandingPhoneNextToTheTransmitter() {
        val s = Street()
        assertTrue(s.board.requestMark(0L).startsWith("No position yet"))
        s.step(10.0, hear = false)
        assertTrue(s.board.requestMark(s.tMs).startsWith("Stop first"))
        assertFalse(s.snap().canMark)
        s.x = 120.0
        s.stand(2, hear = false)
        assertTrue(s.board.requestMark(s.tMs).startsWith("No Wi-Fi heard"))
        s.stand(3)
        assertTrue("120 m away it is too weak to be the transmitter", s.board.requestMark(s.tMs).startsWith("Hold the phone right against"))
        assertTrue(s.snap().canMark)
        assertTrue(s.marks.isEmpty())
    }

    @Test
    fun aMarkTakesTenSecondsOfFixesAndTheStrongestSource() {
        val s = Street()
        s.stand(6)
        s.board.onWifi("66:77:88:99:AA:B0", "\"neighbour\"", -71, s.tMs, s.tMs)
        assertTrue(s.board.requestMark(s.tMs).startsWith("Marking \"\"test\"\""))
        assertTrue(s.snap().marking)
        assertTrue(s.board.requestMark(s.tMs).startsWith("Still marking"))
        s.stand(9)
        assertNull("not yet: ten seconds are not over", s.snap().test)
        s.stand(2)
        val snap = s.snap()
        assertEquals(1, s.marks.size)
        val m = s.marks[0]
        assertEquals("T1", m.label)
        assertEquals(SourcePlacer.boxKey(s.address), m.key)
        assertEquals(0.0, SourcePlacer.distanceM(40.0, -100.0, m.lat, m.lon), 0.5)
        assertEquals(3.0, m.accuracyM, 0.01)
        assertTrue(snap.message.startsWith("Marked T1"))
        assertFalse(snap.marking)
        assertNotNull(snap.test)
        assertEquals(0, snap.test!!.distanceM)
        assertEquals(1, s.board.allMarks.size)
    }

    /**
     * What a desk check on 24 December 2026 showed: a standing phone hears the transmitter beside
     * it only now and then, and the network of the house is heard in between at up to -35.
     */
    @Test
    fun aMarkTakesThePhoneHeldAgainstItEvenWhenItWasLastHeardMostOfAMinuteAgo() {
        val board = SourcePinBoard()
        val here = SourcePlacer.moved(40.0, -100.0, 90.0, 0.0)
        var t = 0L
        fun stand(seconds: Int) = repeat(seconds) { t += 1000L; board.onFix(t, here[0], here[1], 0.0, null, 3.0) }
        stand(5)
        board.onWifi("66:77:88:99:AA:B0", "\"house\"", -36, t, t)
        assertTrue("the house alone is never taken for the transmitter", board.requestMark(t).startsWith("Hold the phone right against"))
        board.onWifi("00:11:22:33:44:50", "\"transmitter\"", -9, t, t)
        stand(4)
        board.onWifi("00:11:22:33:44:50", "\"transmitter\"", -50, t, t)   // one weak reading does not undo the strong one
        stand(46)
        board.onWifi("66:77:88:99:AA:B0", "\"house\"", -36, t, t)        // the house is the only fresh one now
        assertTrue("50 seconds after its strong reading", board.requestMark(t).startsWith("Marking \"\"transmitter\"\""))
        stand(11)
        board.snapshot(t, emptyList())
        assertEquals(1, board.allMarks.size)
        assertEquals(SourcePlacer.boxKey("00:11:22:33:44:50"), board.allMarks[0].key)
        assertEquals(-9, board.allMarks[0].rssi)

        // Past the memory the strong reading no longer counts.
        val late = SourcePinBoard()
        t = 0L
        repeat(5) { t += 1000L; late.onFix(t, here[0], here[1], 0.0, null, 3.0) }
        late.onWifi("00:11:22:33:44:50", "\"transmitter\"", -9, t, t)
        repeat(61) { t += 1000L; late.onFix(t, here[0], here[1], 0.0, null, 3.0) }
        assertTrue(late.requestMark(t).startsWith("No Wi-Fi heard in the last 60 seconds"))
    }

    @Test
    fun aMarkIsDroppedWhenThePhoneMovesOrThePositionIsPoor() {
        val moved = Street()
        moved.stand(6)
        moved.board.requestMark(moved.tMs)
        moved.stand(3)
        moved.step(5.0)
        moved.stand(10)
        assertTrue(moved.snap().message.startsWith("The phone moved"))
        assertTrue(moved.marks.isEmpty())
        val poor = Street()
        poor.accuracyM = 30.0
        poor.stand(6)
        poor.board.requestMark(poor.tMs)
        poor.stand(11)
        assertTrue(poor.snap().message.startsWith("The position is only good to 100 ft"))
        assertTrue(poor.marks.isEmpty())
    }

    @Test
    fun theTestRowShowsTheTruthBesideTheEnginesPinAndCountsPasses() {
        val s = Street(sideM = 20.0)
        s.stand(6)
        s.board.requestMark(s.tMs)
        s.stand(11)
        s.snap()
        assertEquals(1, s.marks.size)
        // Away to the east. The hearings on the way out belong to the stop at the transmitter, so they are no pass.
        s.drive(400.0)
        assertEquals(0, s.snap().test!!.passes)
        assertEquals("not far enough yet", 0, s.farEnough)
        s.drive(700.0)
        assertEquals(0, s.snap().test!!.passes)
        assertEquals("far enough to turn round, said once", 1, s.farEnough)
        s.snap()
        assertEquals(1, s.farEnough)
        // Back past it to the west.
        s.drive(300.0)
        var t = s.snap().test!!
        assertEquals("300 m ahead of the nose, on the road line", 300, t.aheadM)
        assertEquals(0, t.rightM)
        s.drive(-100.0)
        t = s.snap().test!!
        assertEquals(-100, t.aheadM)
        assertNotNull(t.pin)
        assertFalse(t.pin!!.passed)
        assertTrue("the engine puts it near the true place, 100 m behind: ${t.pin!!.alongM}", abs(t.pin!!.alongM + 100) <= 25)
        assertEquals("same place as 1 min ago", t.pin!!.note)
        assertEquals(0, t.passes)
        s.drive(-700.0)
        t = s.snap().test!!
        assertEquals(1, t.passes)
        assertEquals(listOf(1), s.saved)
        assertTrue(t.pin!!.passed)
        // And once more from the west: the second pass.
        s.drive(700.0)
        assertEquals(2, s.snap().test!!.passes)
        assertEquals(listOf(1, 2), s.saved)
        assertEquals("a saved pass is not also said as far enough", 1, s.farEnough)
        s.board.clearMarks()
        assertNull(s.snap().test)
    }

    @Test
    fun anAlertOnOneRadioFindsThePinOfItsBox() {
        val s = Street()
        s.x = -400.0
        s.heading = 90.0
        s.drive(-9.0)
        s.board.onWifi("66:77:88:99:AA:B0", "\"other\"", -60, s.tMs, s.tMs)
        s.board.onBluetooth("c0:ff:ee:00:00:01", -70, s.tMs)
        val alert = SourcePinBoard.Alert("00:11:22:33:44:5c", wifi = true, label = "Patrol router")
        val snap = s.snap(listOf(alert, alert))
        assertEquals(1, snap.rows.size)
        val row = snap.rows[0]
        assertEquals("Patrol router", row.label)
        assertEquals("first time", row.note)
        // The car is 9 m short of the source and last heard it 31 m back, getting stronger. The engine
        // does not use a rising signal, so its middle value is behind the car; what it promises is the range.
        assertFalse(row.passed)
        assertTrue("the true place, 9 m ahead, is inside the range ${row.lowM} to ${row.highM}", row.lowM <= 9 && 9 <= row.highM)
        assertTrue(row.lowM < row.alongM && row.alongM < row.highM)
        assertEquals("the alert source is drawn as a row, the two others as dots", 2, snap.dots.size)
        assertEquals(1, snap.dots.count { it.bluetooth })
        assertEquals(3, snap.placedNearby)
        assertTrue(s.snap(listOf(SourcePinBoard.Alert("FF:FF:FF:00:00:00", true, "never heard"))).rows.isEmpty())
    }

    @Test
    fun aLongStandstillStartsANewDriveWithAnEmptyRoad() {
        val s = Street()
        s.stand(6)
        s.board.requestMark(s.tMs)
        s.stand(11)
        s.snap()
        s.drive(100.0)
        assertTrue("the transmitter is placed while the drive goes on", s.snap().test!!.pin != null)
        // Ten minutes at a standstill is one outing; the place is kept.
        s.stand(600, hear = false)
        s.drive(120.0)
        assertNotNull(s.snap().test!!.pin)
        // More than half an hour without moving: the next drive knows nothing of the last one.
        s.stand(1900, hear = false)
        s.heading = 90.0
        s.step(20.0, hear = false)
        val snap = s.snap()
        assertEquals(0, snap.placedNearby)
        assertTrue(snap.dots.isEmpty())
        assertNotNull("the mark itself is kept", snap.test)
        assertNull("but the engine has no place for it until it is heard again", snap.test!!.pin)
        assertEquals(1, s.board.allMarks.size)
    }

    @Test
    fun placesAreSaidInPlainWords() {
        // The engine works in metres; the screen says feet.
        assertEquals("40 ft ahead", SourcePinBoard.where(12))
        assertEquals("100 ft behind", SourcePinBoard.where(-30))
        assertEquals("beside you", SourcePinBoard.where(1))
        assertEquals("80 ft behind to 180 ft ahead", SourcePinBoard.range(-25, 55))
        assertEquals("130 ft behind to 35 ft behind", SourcePinBoard.range(-40, -10))
        assertEquals("under 20 ft to the foot", 13, SourcePinBoard.feet(4))
        assertEquals("beyond 200 ft to ten feet", 490, SourcePinBoard.feet(150))
        assertEquals("never negative", 100, SourcePinBoard.feet(-30))
    }

    /**
     * The phone stamps a Wi-Fi hearing three seconds after the radio heard it. Passed at 15 m/s
     * that is 45 m of road, and it leans the way the car drives: two passes in opposite
     * directions put one source 90 m apart. The board takes the three seconds off.
     */
    @Test
    fun aLateWifiStampDoesNotPullThePlaceAlongWithTheCar() {
        fun apartM(allowedMs: Long): Double {
            val placer = SourcePlacer()
            val board = SourcePinBoard(placer, SourcePinBoard.Config(wifiStampLateMs = allowedMs))
            var tMs = 0L
            var x = -800.0
            val before = ArrayDeque<Double>()
            fun driveTo(toX: Double) {
                val east = toX > x
                before.clear()
                while (abs(toX - x) > 0.5) {
                    val step = minOf(15.0, abs(toX - x))
                    tMs += 1000L
                    x += if (east) step else -step
                    val p = SourcePlacer.moved(40.0, -100.0, 90.0, x)
                    board.onFix(tMs, p[0], p[1], step, if (east) 90.0 else 270.0, 3.0)
                    before.addLast(x)
                    if (before.size > 4) before.removeFirst()
                    // A scan every three seconds. The radio heard the source where the car was three
                    // seconds ago; the phone stamps the hearing with the time now.
                    if (tMs % 3000L == 0L && before.size == 4) {
                        val d = abs(before.first())
                        if (d <= 150.0) board.onWifi("00:11:22:33:44:50", "\"test\"", (-30 - d / 3.0).toInt(), tMs, tMs)
                    }
                }
            }
            driveTo(800.0)
            driveTo(-800.0)
            val passes = placer.passesOf(SourcePlacer.boxKey("00:11:22:33:44:50"))
            assertEquals("one pass each way", 2, passes.size)
            return SourcePlacer.distanceM(passes[0].lat, passes[0].lon, passes[1].lat, passes[1].lon)
        }
        val untouched = apartM(0L)
        val corrected = apartM(3_000L)
        assertTrue("with the stamp taken as it comes the two directions disagree by about 90 m: $untouched", untouched > 70.0)
        assertTrue("with three seconds taken off they agree: $corrected", corrected < 20.0)
    }

    @Test
    fun theNetworksOfOneBoxShareOneName() {
        assertEquals(SourcePlacer.boxKey("00:11:22:33:44:50"), SourcePlacer.boxKey("02:11:22:33:44:51"))
        assertTrue(SourcePlacer.boxKey("00:11:22:33:44:50") != SourcePlacer.boxKey("00:11:22:33:45:50"))
    }

    @Test
    fun aSourceWhoseLevelHoldsWhileTheCarCoversGroundMovesWithIt() {
        val board = SourcePinBoard(config = SourcePinBoard.Config(wifiStampLateMs = 0L))
        val bus = "00:11:22:33:44:50"
        val alert = listOf(SourcePinBoard.Alert(bus, true, "Patrol router"))
        var t = 0L
        // The car drives east at 12 m/s; the source is heard every three seconds at about -78, never more than 2 dB off.
        fun drive(seconds: Int) = repeat(seconds) {
            t += 1000L
            val p = SourcePlacer.moved(40.0, -100.0, 90.0, t / 1000.0 * 12.0)
            board.onFix(t, p[0], p[1], 12.0, 90.0, 3.0)
            if (t % 3000L == 0L) board.onWifi(bus, "", -79 + ((t / 3000L) % 3).toInt(), t, t)
        }
        drive(20)
        val early = board.snapshot(t, alert).rows.firstOrNull()
        assertNotNull("the engine pins it", early)
        assertEquals("180 m of driving is not enough to tell", 0, early!!.withYouM)
        drive(40)
        val snap = board.snapshot(t, alert)
        val row = snap.rows.first()
        assertTrue("its level held over ${row.withYouM} m of driving", row.withYouM >= 305)
        assertEquals(1, snap.withYou)
    }

    @Test
    fun heardByAListeningBoxASourceNeedsAMileOfSteadyLevelNotAThousandFeet() {
        val board = SourcePinBoard()
        val far = "00:11:22:33:44:60"
        val alert = listOf(SourcePinBoard.Alert(far, true, "Patrol router"))
        var t = 0L
        // The car drives east at 27 m/s (60 mph); the box hears the source twice a second, always within 3 dB.
        fun drive(seconds: Int) = repeat(seconds * 2) {
            t += 500L
            val p = SourcePlacer.moved(40.0, -100.0, 90.0, t / 1000.0 * 27.0)
            if (t % 1000L == 0L) board.onFix(t, p[0], p[1], 27.0, 90.0, 3.0)
            board.onListenerWifi(far, "", -84 + ((t / 500L) % 3).toInt(), t, t)
        }
        drive(30)
        val early = board.snapshot(t, alert)
        assertEquals("half a mile of steady level: a standing source far off the road does that too", 0, early.rows.first().withYouM)
        assertEquals(0, early.withYou)
        drive(40)
        val late = board.snapshot(t, alert)
        assertTrue("over a mile it travels with the car", late.rows.first().withYouM >= 1609)
        assertEquals(1, late.withYou)
    }

    @Test
    fun aListeningBoxSourceStillBeingApproachedHasARangeThatReachesAheadUntilItsLevelFalls() {
        val dense = SourcePinBoard()
        val plain = SourcePinBoard()
        val source = "00:11:22:33:44:70"
        val alert = listOf(SourcePinBoard.Alert(source, true, "Patrol router"))
        var t = 0L
        // The car drives east at 13 m/s past a source 400 m down the road; heard twice a second, 1 dB weaker per 5 m.
        fun driveTo(carM: Double) {
            while (t / 1000.0 * 13.0 < carM) {
                t += 500L
                val at = t / 1000.0 * 13.0
                val p = SourcePlacer.moved(40.0, -100.0, 90.0, at)
                if (t % 1000L == 0L) { dense.onFix(t, p[0], p[1], 13.0, 90.0, 3.0); plain.onFix(t, p[0], p[1], 13.0, 90.0, 3.0) }
                val level = (-45.0 - abs(400.0 - at) / 5.0).toInt().coerceAtLeast(-88)
                dense.onListenerWifi(source, "", level, t, t)
                plain.onWifi(source, "", level, t, t, false, SourcePinBoard.Config().listenerStampLateMs)
            }
        }
        driveTo(225.0)
        val coming = dense.snapshot(t, alert).rows.first()
        val asBefore = plain.snapshot(t, alert).rows.first()
        assertTrue("175 m short and still rising: the range reaches well ahead of the car, was ${coming.highM}", coming.highM >= 60)
        assertTrue("and behind it, was ${coming.lowM}", coming.lowM <= -24)
        assertTrue("the same hearings from a phone keep the engine's own range", asBefore.highM < coming.highM)
        assertEquals("the place itself is the engine's", asBefore.alongM, coming.alongM)
        driveTo(460.0)
        val gone = dense.snapshot(t, alert).rows.first()
        val goneBefore = plain.snapshot(t, alert).rows.first()
        assertEquals("60 m past and 12 dB down: the range is the engine's own again", goneBefore.lowM, gone.lowM)
        assertEquals(goneBefore.highM, gone.highM)
        assertTrue("and it is short, was ${gone.lowM}..${gone.highM}", gone.highM - gone.lowM <= 45)
        assertTrue("around where the source is", gone.lowM - 15 <= -60 && -60 <= gone.highM + 15)
    }

    @Test
    fun thousandsOfBoxesHeardByAListeningBoxBeforeAndAfterTheFirstFixDoNoHarm() {
        val board = SourcePinBoard()
        fun address(i: Int) = String.format("00:11:22:%02X:%02X:00", i / 256, i % 256)
        // Before the first position fix nothing can be kept; afterwards the list of boxes is thinned as it grows.
        for (i in 0 until 1700) board.onListenerWifi(address(i), "", -80, 1_000L + i, 1_000L + i)
        var t = 10_000L
        repeat(200) { s ->
            t += 1000L
            val p = SourcePlacer.moved(40.0, -100.0, 90.0, s * 12.0)
            board.onFix(t, p[0], p[1], 12.0, 90.0, 3.0)
            for (i in 0 until 20) board.onListenerWifi(address(s * 20 + i), "", -75, t + 900L, t + 900L)
            board.onBluetooth(address(s), -70, t)
        }
        val snap = board.snapshot(t, emptyList())
        assertTrue("the boxes just heard are on the map, was ${snap.placedNearby}", snap.placedNearby >= 20)
        assertTrue("never more dots than the map has room for, was ${snap.dots.size}", snap.dots.size in 1..SourcePinBoard.Config().maxDots)
        val strip = SourcePinBoard.Config()
        assertTrue("every dot within the map's stretch of road", snap.dots.all { it.alongM >= -strip.stripBehindM.toFloat() && it.alongM <= strip.stripAheadM.toFloat() })
        // Far more boxes were heard than the map shows: the ones left behind are not counted as nearby.
        assertTrue("was ${snap.placedNearby}", snap.placedNearby < 1_000)
    }

    @Test
    fun aHearingOfThePhoneBesideTheListeningBoxGivesTheRowAheadOrBehindAndPlacesNothing() {
        val with = SourcePinBoard()
        val without = SourcePinBoard()
        val source = "00:11:22:33:44:90"
        val alert = listOf(SourcePinBoard.Alert(source, true, "Patrol router (router)"))
        val compared = ArrayList<EndsGuess.Compared>()
        with.onEnds = { compared += it }
        var t = 0L
        // The car drives east at 13 m/s towards a source 400 m down the road; the box at the back hears it twice a second.
        while (t < 24_000L) {
            t += 500L
            val at = t / 1000.0 * 13.0
            val p = SourcePlacer.moved(40.0, -100.0, 90.0, at)
            if (t % 1000L == 0L) { with.onFix(t, p[0], p[1], 13.0, 90.0, 3.0); without.onFix(t, p[0], p[1], 13.0, 90.0, 3.0) }
            val level = (-45.0 - abs(400.0 - at) / 5.0).toInt().coerceAtLeast(-88)
            with.onListenerWifi(source, "", level, t, t)
            without.onListenerWifi(source, "", level, t, t)
            // The phone at the front hears it once, at 18 s, as well as the box does (-78); its stamp runs three seconds late and it arrives later still.
            if (t == 22_000L) with.onPhoneWifiBeside(source, -78, 18_000L + 3_000L)
        }
        val row = with.snapshot(t, alert).rows.first()
        val plain = without.snapshot(t, alert).rows.first()
        assertEquals("one hearing of the phone was set beside the box", 1, compared.size)
        assertEquals(18_000L, compared.first().atMs)
        assertEquals("the box's level of that moment, not of now", -77.7, compared.first().routerDb, 0.1)
        assertEquals("as strong on the phone as at the back: ahead", 1, row.ends)
        assertEquals(1, row.endsHearings)
        assertEquals("heard at 18 s, shown at 24 s", 6, row.endsAgeS)
        assertTrue(SourcePinBoard.endsWords(row), SourcePinBoard.endsWords(row).startsWith("AHEAD? "))
        assertEquals("no guess without the phone", 0, plain.ends)
        assertEquals("", SourcePinBoard.endsWords(plain))
        assertEquals("the phone's hearing places nothing", plain.alongM, row.alongM)
        assertEquals(plain.lowM, row.lowM)
        assertEquals(plain.highM, row.highM)
        // A second hearing, at 22 s, 14 dB weaker on the phone than at the back (-81 against -67).
        with.onPhoneWifiBeside(source, -81, 22_000L + 3_000L)
        val both = with.snapshot(t, alert).rows.first()
        assertEquals("two hearings, on average well under the box: behind", -1, both.ends)
        assertEquals(2, both.endsHearings)
    }

    /**
     * A drive at 13 m/s past twenty standing sources 250 m apart, 20 m off the road. The box at the back hears each
     * twice a second within 250 m; the phone hears each every three seconds while it is 40 to 150 m off along the
     * road, [aheadDb] against the box when the source is ahead and [behindDb] when it is behind, and its hearings
     * arrive four seconds late. Ends 200 m past the last source.
     */
    private fun driveWithAReceiverAtEachEnd(board: SourcePinBoard, aheadDb: Int, behindDb: Int, fixesStretch: Double = 1.0): Pair<Long, String> {
        fun source(i: Int) = String.format("00:11:22:33:%02X:50", i)
        fun place(i: Int) = 400.0 + i * 250.0
        fun level(alongM: Double) = (-45.0 - (hypot(alongM, 20.0) - 20.0) / 6.0).roundToInt()
        var t = 0L
        while (t / 1000.0 * 13.0 < place(19) + 200.0) {
            t += 500L
            val at = t / 1000.0 * 13.0
            if (t % 1000L == 0L) {
                // With a stretch the fixes lie further apart than the reported speed covers in a second.
                val p = SourcePlacer.moved(40.0, -100.0, 90.0, at * fixesStretch)
                board.onFix(t, p[0], p[1], 13.0, 90.0, 3.0)
            }
            for (i in 0 until 20) {
                val x = place(i) - at
                if (hypot(x, 20.0) <= 250.0) board.onListenerWifi(source(i), "", level(x), t, t)
                if (t % 3000L == 0L) {
                    val heardAt = t - 4_000L
                    val xThen = place(i) - heardAt / 1000.0 * 13.0
                    if (abs(xThen) in 40.0..150.0) {
                        board.onPhoneWifiBeside(source(i), level(xThen) + if (xThen > 0) aheadDb else behindDb, heardAt + 3_000L)
                    }
                }
            }
            if (t % 1000L == 0L) board.snapshot(t, emptyList())
        }
        return t to source(19)
    }

    @Test
    fun theBoardJudgesThePhonesHearingsOnceTheirSourcesArePassedAndFindsThatTheTwoEndsTellAheadFromBehind() {
        val board = SourcePinBoard()
        val judged = ArrayList<Double>()
        board.onEndsJudged = { _, _, aheadM -> judged += aheadM }
        val (t, last) = driveWithAReceiverAtEachEnd(board, aheadDb = -1, behindDb = -6)
        val snap = board.snapshot(t, listOf(SourcePinBoard.Alert(last, true, "Patrol router (router)")))
        val c = snap.endsCheck!!
        assertEquals(EndsGuess.Standing.WORKS, c.standing)
        assertTrue("at least thirty of each kind: ${c.ahead} ahead, ${c.behind} behind", c.ahead >= 30 && c.behind >= 30)
        assertEquals("the phone reads 5 dB stronger for a source ahead", 5.0, c.gapDb, 1.0)
        assertEquals(-3.5, c.cutDb, 1.0)
        assertTrue("every judged hearing was made 100 to 500 ft off", judged.all { abs(it) in 30.5..152.4 })
        assertEquals(c.ahead, judged.count { it > 0 })
        assertTrue(SourcePinBoard.endsCheckWords(c), SourcePinBoard.endsCheckWords(c).startsWith("FRONT/BACK WORKS"))
        // The last source is 200 m behind; the phone's newest hearings of it were made with it behind, 6 dB under the box.
        assertEquals(-1, snap.rows.first().ends)
    }

    @Test
    fun aHearingIsJudgedByTheSameCountOfMetresItsSourceIsPlacedIn() {
        // The fixes lie 8 of 100 further apart than the reported speed says, as a position that wanders does on a
        // real road. A count summed from the distances between fixes then runs 8 of 100 longer than the placer's,
        // which is summed from the speeds; over the half minute and more between a hearing and its judging that
        // is 150 ft. The first drive with the check went wrong on exactly this.
        val board = SourcePinBoard()
        val judged = ArrayList<Pair<Double, Double>>()
        board.onEndsJudged = { _, diffDb, aheadM -> judged += diffDb to aheadM }
        val (t, last) = driveWithAReceiverAtEachEnd(board, aheadDb = -1, behindDb = -6, fixesStretch = 1.08)
        val c = board.snapshot(t, listOf(SourcePinBoard.Alert(last, true, "Patrol router (router)"))).endsCheck!!
        assertTrue("hearings of both kinds were judged: ${c.ahead} ahead, ${c.behind} behind", c.ahead >= 30 && c.behind >= 30)
        assertTrue("about as many behind as ahead, as they were made: ${c.ahead} and ${c.behind}", abs(c.ahead - c.behind) <= (c.ahead + c.behind) / 5)
        // The made-up phone reads 1 dB under the box for a source ahead and 6 dB under it for one behind.
        val wrongSide = judged.count { (diffDb, aheadM) -> (aheadM > 0) != (diffDb > -3.5) }
        assertEquals("every hearing is put on the side it was made on", 0, wrongSide)
        assertTrue("every judged hearing was made 100 to 500 ft off", judged.all { abs(it.second) in 30.5..152.4 })
        assertEquals(EndsGuess.Standing.WORKS, c.standing)
        assertEquals(5.0, c.gapDb, 1.0)
    }

    @Test
    fun anAlertPassedBeforeIsShownWhereItWasAndSaysThatItIsFromMemory() {
        val board = SourcePinBoard()
        val source = "00:11:22:33:44:90"
        val alert = listOf(SourcePinBoard.Alert(source, true, "Patrol router (router)"))
        fun level(alongM: Double) = (-45.0 - (hypot(alongM, 20.0) - 20.0) / 6.0).roundToInt()
        var t = 0L
        var at = 0.0
        fun drive(toM: Double) {
            val step = if (toM >= at) 6.5 else -6.5
            while (abs(toM - at) > 3.3) {
                t += 500L; at += step
                if (t % 1000L == 0L) {
                    val p = SourcePlacer.moved(40.0, -100.0, 90.0, at)
                    board.onFix(t, p[0], p[1], 13.0, if (step > 0) 90.0 else 270.0, 3.0)
                }
                // A listening box in the car hears the source, standing at 400 m, out to 250 m.
                if (abs(400.0 - at) <= 250.0) board.onListenerWifi(source, "", level(400.0 - at), t, t)
            }
        }
        drive(1200.0)
        val passed = board.snapshot(t, alert).rows.single()
        assertTrue(passed.passed)
        assertFalse(passed.remembered)
        assertEquals("", SourcePinBoard.memoryWords(passed))
        // Back the same road, to 200 m short of it: the box has just begun to hear it again, faintly.
        drive(600.0)
        val row = board.snapshot(t, alert).rows.single()
        assertTrue("drawn where it was", row.remembered)
        assertEquals("200 m ahead", 200.0, row.alongM.toDouble(), 15.0)
        assertFalse(row.passed)
        assertTrue(row.note, row.note.startsWith("seen here"))
        assertTrue(SourcePinBoard.memoryWords(row), SourcePinBoard.memoryWords(row).startsWith("FROM MEMORY: seen here"))
        assertEquals("the range of a remembered place, not the wide one of a source only just heard", 32, row.highM - row.alongM)
        assertEquals(-32, row.lowM - row.alongM)
        assertEquals("on the road the car drove: no side", 0, row.side)
        assertTrue(SourcePinBoard.whereWords(row), SourcePinBoard.whereWords(row).endsWith("ft ahead"))
        // The same place seen from a side road: its straight distance and its side, since it is not ahead.
        val side = row.copy(alongM = 30, side = -1, sideSure = true, offM = 90, awayM = 95)
        assertEquals("310 ft, LEFT", SourcePinBoard.whereWords(side))
    }

    @Test
    fun whenTheTwoEndsHearAlikeTheBoardSaysSoAndGivesNoGuess() {
        val board = SourcePinBoard()
        val (t, last) = driveWithAReceiverAtEachEnd(board, aheadDb = -3, behindDb = -3)
        val snap = board.snapshot(t, listOf(SourcePinBoard.Alert(last, true, "Patrol router (router)")))
        val c = snap.endsCheck!!
        assertEquals(EndsGuess.Standing.ALIKE, c.standing)
        assertEquals(0.0, c.gapDb, 1.0)
        assertEquals("no guess on the row", 0, snap.rows.first().ends)
        assertTrue(SourcePinBoard.endsCheckWords(c), SourcePinBoard.endsCheckWords(c).startsWith("FRONT/BACK OFF"))
        assertEquals("", SourcePinBoard.endsCheckWords(null))
    }

    @Test
    fun theMapSaysSoWhenTheCarsOwnPositionIsRoughOrMissing() {
        val board = SourcePinBoard()
        assertEquals("before the first fix there is nothing to say", "", board.snapshot(0L, emptyList()).fixNote)
        val p = SourcePlacer.moved(40.0, -100.0, 90.0, 0.0)
        board.onFix(1_000L, p[0], p[1], 20.0, 90.0, 4.0)
        assertEquals("a good fix", "", board.snapshot(1_500L, emptyList()).fixNote)
        board.onFix(2_000L, p[0], p[1], 20.0, 90.0, 86.0)
        val rough = board.snapshot(2_500L, emptyList()).fixNote
        assertTrue(rough, rough.startsWith("POSITION ROUGH") && rough.contains("280 ft"))
        board.onFix(3_000L, p[0], p[1], 20.0, 90.0, 5.0)
        assertEquals("good again", "", board.snapshot(3_500L, emptyList()).fixNote)
        val none = board.snapshot(3_000L + 205_000L, emptyList()).fixNote
        assertTrue(none, none.startsWith("NO POSITION for 205 s"))
    }

    @Test
    fun aPassHeardOnlyByThePhoneAfterOneHeardByTheListeningBoxKeepsTheEnginesOwnRange() {
        val both = SourcePinBoard()
        val phoneOnly = SourcePinBoard()
        val source = "00:11:22:33:44:80"
        val alert = listOf(SourcePinBoard.Alert(source, true, "Patrol router"))
        var t = 0L
        var at = 0.0
        fun fix() {
            val p = SourcePlacer.moved(40.0, -100.0, 90.0, at)
            both.onFix(t, p[0], p[1], 13.0, 90.0, 3.0); phoneOnly.onFix(t, p[0], p[1], 13.0, 90.0, 3.0)
        }
        // First pass, source at 400 m: the listening box hears it on one board, the phone on the other.
        while (at < 700.0) {
            t += 500L; at += 6.5
            if (t % 1000L == 0L) fix()
            val level = (-45.0 - abs(400.0 - at) / 5.0).toInt()
            if (level >= -88) {
                both.onListenerWifi(source, "", level, t, t)
                phoneOnly.onWifi(source, "", level, t, t, false, 0L)
            }
        }
        // Two silent minutes and a mile and a half later the cable is out: the phone alone hears it coming up again.
        while (at < 2_900.0) {
            t += 500L; at += 6.5
            if (t % 1000L == 0L) fix()
            val level = (-45.0 - abs(3_100.0 - at) / 5.0).toInt()
            if (level >= -88) {
                both.onWifi(source, "", level, t, t, false, 0L)
                phoneOnly.onWifi(source, "", level, t, t, false, 0L)
            }
        }
        val a = both.snapshot(t, alert).rows.first()
        val b = phoneOnly.snapshot(t, alert).rows.first()
        assertEquals("the wide range of a listening box is not carried over to a pass it did not hear", b.lowM, a.lowM)
        assertEquals(b.highM, a.highM)
    }

    @Test
    fun aSourceThatHeldItsLevelAndThenRisesFarAboveItIsBeingPassedAndLosesTheLabel() {
        val board = SourcePinBoard(config = SourcePinBoard.Config(wifiStampLateMs = 0L))
        val bus = "00:11:22:33:44:70"
        val alert = listOf(SourcePinBoard.Alert(bus, true, "Patrol router"))
        var t = 0L
        fun step(rssi: Int) {
            t += 1000L
            val p = SourcePlacer.moved(40.0, -100.0, 90.0, t / 1000.0 * 12.0)
            board.onFix(t, p[0], p[1], 12.0, 90.0, 3.0)
            board.onWifi(bus, "", rssi, t, t)
        }
        repeat(40) { step(-86 + it % 3) }
        assertTrue("held its level over 1,000 ft: taken to move with the car", board.snapshot(t, alert).rows.first().withYouM >= 305)
        // Then the car reaches it: the level climbs 30 dB in a few seconds, as it does only for a source that is passed.
        for (rssi in listOf(-78, -70, -62, -55, -60, -70)) step(rssi)
        val after = board.snapshot(t, alert)
        assertEquals("it stood after all", 0, after.rows.first().withYouM)
        assertEquals(0, after.withYou)
    }

    @Test
    fun aStandingSourceIsNotTakenToMoveWithTheCar() {
        val s = Street()
        s.x = -300.0
        s.drive(300.0)
        val snap = s.board.snapshot(s.tMs, listOf(SourcePinBoard.Alert(s.address, true, "Patrol router")))
        assertEquals(0, snap.rows.first().withYouM)
        assertEquals(0, snap.withYou)
    }

    @Test
    fun anOpenOrPassengerNamedNetworkFromTheSameBoxMarksABus() {
        fun tagAfter(also: (SourcePinBoard, Long) -> Unit): String {
            val s = Street()
            s.x = -200.0
            while (s.x < 100.0) {
                s.step(20.0)
                if (s.tMs % 3000L == 0L) also(s.board, s.tMs)
            }
            return s.board.snapshot(s.tMs, listOf(SourcePinBoard.Alert(s.address, true, "Patrol router"))).rows.first().tag
        }
        assertEquals("nothing else heard from the box", "", tagAfter { _, _ -> })
        assertEquals(SourcePinBoard.BUS_TAG, tagAfter { b, t -> b.onWifi("02:11:22:33:44:50", "Onward", -70, t, t, open = true) })
        assertEquals("a passenger name is enough", SourcePinBoard.BUS_TAG, tagAfter { b, t -> b.onWifi("02:11:22:33:44:51", "City Transit WiFi", -70, t, t) })
        assertEquals("an open network of another box says nothing", "", tagAfter { b, t -> b.onWifi("02:11:22:33:55:50", "Onward", -70, t, t, open = true) })
    }

    @Test
    fun aLevelGivesACrudeDistance() {
        assertEquals(10, SourcePinBoard.offRoadByLevel(-65, false))
        assertEquals(100, SourcePinBoard.offRoadByLevel(-90, false))
        assertEquals(10, SourcePinBoard.offRoadByLevel(-83, true))
        assertEquals("never nearer than 3 m", 3, SourcePinBoard.offRoadByLevel(-20, false))
        assertEquals("never further than 150 m", 150, SourcePinBoard.offRoadByLevel(-110, false))
    }

    // ---- Timed readings (the phone times a reply of the source; see TimedFix)

    /**
     * One second of driving, and at the end of it a timed reading of the transmitter: the true distance and, as
     * on the real phone, some two miles on top that the router's own wait puts there.
     */
    private fun Street.timedStep(speedMps: Double, hear: Boolean, extraM: Double = 3_000.0) {
        step(speedMps, hear)
        val d = hypot(x, sideM)
        if (d <= 160.0) board.onTimed(address, d + extraM, tMs, -60)
    }

    @Test
    fun beforeThePass_timedReadingsGiveNoDistance_onlyHowFastTheGapCloses() {
        val s = Street(sideM = 30.0)
        s.x = -260.0
        val alert = listOf(SourcePinBoard.Alert(s.address, true, "Test alert"))
        while (s.x < -20.0) s.timedStep(15.0, hear = true)
        val r = s.snap(alert).rows[0]
        assertFalse("no timed place before the pass", r.timedPlace)
        assertEquals(0, r.timedM)
        assertTrue(r.timedN >= 5)
        assertTrue("closing ${r.closingMps}", r.closingMps > 3f)
        assertEquals("", r.timedKind)
    }

    @Test
    fun onceTheSourceIsPassed_timedReadingsGiveAMeasuredPlace_withItsDistanceOffTheRoad() {
        val s = Street(sideM = 30.0)
        s.x = -260.0
        val alert = listOf(SourcePinBoard.Alert(s.address, true, "Test alert"))
        while (s.x < 60.0) s.timedStep(15.0, hear = true)
        val snap = s.snap(alert)
        assertEquals(1, snap.rows.size)
        val r = snap.rows[0]
        assertTrue("its place is the timed one", r.timedPlace)
        assertEquals("STANDING", r.timedKind)
        // The car is some 60 m past the point the transmitter stands beside.
        assertTrue("along ${r.alongM}", abs(r.alongM - (-s.x).roundToInt()) <= 10)
        assertTrue("off the road ${r.offM}", abs(r.offM - 30) <= 12)
        // A straight street cannot say which side.
        assertEquals(0, r.side)
        assertFalse(r.sideSure)
        assertTrue(r.passed)
        // The distance now, the router's two miles taken out.
        assertTrue("timed ${r.timedM}", abs(r.timedM - hypot(s.x, 30.0)) <= 12.0)
        assertTrue(snap.bare.isEmpty() && snap.unplaced.isEmpty())
    }

    @Test
    fun anAlertWithNoPlace_stillShowsThatItIsTimed() {
        val s = Street(sideM = 10.0)
        s.x = -120.0
        val alert = listOf(SourcePinBoard.Alert(s.address, true, "Test alert"))
        // Never heard by the scans the place is made from; two timed readings only.
        repeat(2) { s.timedStep(15.0, hear = false) }
        val snap = s.snap(alert)
        assertTrue(snap.rows.isEmpty())
        assertEquals(listOf("Test alert"), snap.unplaced)
        assertEquals(1, snap.bare.size)
        val r = snap.bare[0]
        assertFalse(r.placed)
        assertFalse(r.timedPlace)
        assertEquals(2, r.timedN)
        assertEquals(0, r.timedM)
    }

    @Test
    fun timedReadingsAlone_placeAnAlertTheLevelsNeverPlaced_onceItIsPassed() {
        val s = Street(sideM = 0.0)
        s.x = -200.0
        val alert = listOf(SourcePinBoard.Alert(s.address, true, "Test alert"))
        while (s.x < 60.0) s.timedStep(15.0, hear = false)
        val snap = s.snap(alert)
        assertEquals(1, snap.rows.size)
        assertTrue(snap.unplaced.isEmpty() && snap.bare.isEmpty())
        val r = snap.rows[0]
        assertTrue(r.placed && r.timedPlace)
        assertTrue("along ${r.alongM}", abs(r.alongM - (-s.x).roundToInt()) <= 12)
    }

    @Test
    fun twoNetworksOfOneBox_areNotPutTogether() {
        // The second network of the same box answers 70 m later than the first. Put together, the readings would fit nothing.
        val s = Street(sideM = 20.0)
        s.x = -200.0
        val other = s.address.dropLast(1) + "1"
        val alert = listOf(SourcePinBoard.Alert(s.address, true, "Test alert"))
        var k = 0
        while (s.x < 60.0) {
            s.step(15.0, hear = false)
            val d = hypot(s.x, 20.0)
            if (d <= 160.0) {
                if (k++ % 2 == 0) s.board.onTimed(s.address, d + 3_000.0, s.tMs, -60) else s.board.onTimed(other, d + 3_070.0, s.tMs, -60)
            }
        }
        val r = s.snap(alert).rows[0]
        assertTrue(r.timedPlace)
        assertTrue("along ${r.alongM}", abs(r.alongM - (-s.x).roundToInt()) <= 12)
    }

    @Test
    fun aTimedReadingGrownOld_isNamedAsOld() {
        val s = Street(sideM = 10.0)
        s.x = -120.0
        val alert = listOf(SourcePinBoard.Alert(s.address, true, "Test alert"))
        repeat(2) { s.timedStep(15.0, hear = false) }
        repeat(8) { s.step(15.0, hear = false) }
        val r = s.snap(alert).bare[0]
        assertEquals(0, r.timedM)
        assertEquals(8, r.timedAgeS)
        assertEquals(2, r.timedN)
        assertEquals("TIMED · last reply 8 s ago", SourcePinBoard.timedWords(r))
        // And after half a minute nothing of it is left.
        repeat(30) { s.step(15.0, hear = false) }
        assertEquals(0, s.snap(alert).bare[0].timedN)
    }

    @Test
    fun aTimedReadingWithNoPositionFix_isLeftOut() {
        val board = SourcePinBoard()
        board.onTimed("00:11:22:33:44:50", 3_040.0, 5_000L, -60)
        val snap = board.snapshot(6_000L, listOf(SourcePinBoard.Alert("00:11:22:33:44:50", true, "Test alert")))
        assertEquals(0, snap.bare[0].timedN)
    }

    @Test
    fun timedWords_areInFeetAndMilesAnHour() {
        fun row(m: Int, age: Int, n: Int, closing: Float, kind: String = "", place: Boolean = false) =
            SourcePinBoard.Row("x", 0, 0, 0, false, "", timedM = m, timedAgeS = age, timedN = n, closingMps = closing, timedKind = kind, timedPlace = place)
        assertEquals("", SourcePinBoard.timedWords(row(0, 0, 0, Float.NaN)))
        // The distance is only there once the router's own extra length is known.
        assertEquals("TIMED 470 ft away · closing 31 mph", SourcePinBoard.timedWords(row(142, 0, 5, 13.9f)))
        assertEquals("TIMED 100 ft away · 3 s ago · going away 20 mph", SourcePinBoard.timedWords(row(30, 3, 5, -9f)))
        assertEquals("TIMED 100 ft away · distance steady", SourcePinBoard.timedWords(row(30, 1, 5, 0.3f)))
        // Before that: how many replies, and how fast the gap closes.
        assertEquals("TIMED · 7 replies · closing 31 mph", SourcePinBoard.timedWords(row(0, 1, 7, 13.9f)))
        assertEquals("TIMED · 1 reply", SourcePinBoard.timedWords(row(0, 0, 1, Float.NaN)))
        assertEquals("TIMED · last reply 9 s ago", SourcePinBoard.timedWords(row(0, 9, 4, 13.9f)))
        assertEquals("COMING TOWARDS YOU", SourcePinBoard.timedKindWords(row(0, 0, 8, 30f, "ONCOMING")))
        assertEquals("DRIVING ALONG WITH YOU", SourcePinBoard.timedKindWords(row(0, 0, 8, 0f, "WITH_YOU")))
        assertEquals("TIMED PLACE · it stands still", SourcePinBoard.timedKindWords(row(30, 0, 9, 9f, "STANDING", place = true)))
        assertEquals("", SourcePinBoard.timedKindWords(row(0, 0, 2, Float.NaN)))
    }

    @Test
    fun aTimedReadingBetweenTwoFixes_isFiledWhereTheCarWasThen_notAtTheLastFix() {
        // On the road an answer comes while the car is between two fixes, and the next fix is not there yet. Filed at
        // the last fix, every reading of a pass at 15 m/s lies some 10 m behind where the car was, and so does the
        // place made from them (an outside audit, 27 December 2026).
        val s = Street(sideM = 30.0)
        s.x = -260.0
        val alert = listOf(SourcePinBoard.Alert(s.address, true, "Test alert"))
        while (s.x < 60.0) {
            s.step(15.0, hear = true)
            val x = s.x + 0.7 * 15.0
            val d = hypot(x, 30.0)
            if (d <= 160.0) s.board.onTimed(s.address, d + 3_000.0, s.tMs + 700L, -60)
        }
        val r = s.snap(alert).rows[0]
        assertTrue("its place is the timed one", r.timedPlace)
        assertTrue("along ${r.alongM}, with the car ${s.x.roundToInt()} m past the place", abs(r.alongM - (-s.x).roundToInt()) <= 4)
    }
}
