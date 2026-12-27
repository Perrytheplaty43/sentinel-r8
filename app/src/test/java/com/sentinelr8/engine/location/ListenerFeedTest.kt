package com.sentinelr8.engine.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListenerFeedTest {

    @Test
    fun aReadingLandsOnThePhonesClockAtItsChannelsShareOfTheLook() {
        val feed = ListenerFeed()
        // The box says 100.00 s when the phone's clock reads 500.000 s: the clocks differ by 400.000 s.
        assertNull(feed.onLine("#hello,boot=7,now=100.00", 500_000L))
        assertEquals(7, feed.boot)
        assertNull(feed.onLine("#look,101.00,101.60,1,6,11", 501_700L))
        val h = feed.onLine("101.00,101.60,aa:bb:cc:dd:ee:ff,6,-60,-92,6,a name, with a comma", 501_700L)!!
        // Channel 6 is the second of three: the middle of the second third of the look is 101.30 s.
        assertEquals(501_300L, h.heardAtMs)
        assertEquals("AA:BB:CC:DD:EE:FF", h.address)
        assertEquals(-60, h.rawRssi)
        assertEquals(-68, h.rssi)
        assertEquals("a name, with a comma", h.name)
        assertEquals(1L, feed.hearings)
    }

    @Test
    fun aLateClockLineNeverMovesTheTie() {
        val feed = ListenerFeed()
        feed.onLine("#hello,boot=1,now=10.00", 20_300L)   // 300 ms late
        feed.onLine("#now,11.00", 21_005L)                // 5 ms late: the best of the three
        feed.onLine("#now,12.00", 22_250L)                // 250 ms late
        assertEquals(10_005.0, feed.offsetMs!!, 0.001)
    }

    @Test
    fun fiveGigahertzKeepsItsOwnChannelOrderAndGain() {
        val feed = ListenerFeed()
        feed.onLine("#hello,boot=1,now=0.00", 1_000L)
        feed.onLine("#look,10.00,10.40,1,6,11", 11_500L)
        feed.onLine("#look,10.00,11.00,36,40,44,48", 11_500L)
        val five = feed.onLine("10.00,11.00,AA:BB:CC:DD:EE:01,48,-70,-95,48,", 12_100L)!!
        assertEquals(1_000L + 10_875L, five.heardAtMs)   // the last quarter of a one-second look
        assertEquals(-75, five.rssi)
        val wide = feed.onLine("10.00,11.00,AA:BB:CC:DD:EE:03,44/80,-60,0,1,", 12_100L)!!   // a wide network: channel and width
        // The channel is also kept as the box wrote it: a timed reply has to be asked for on the whole block.
        assertEquals("44/80", wide.spec)
        assertEquals("48", five.spec)
        assertEquals(AskPlan.Channel(44, 5220, 80, 5210), AskPlan.channelOf(wide.spec))
        assertEquals(44, wide.channel)
        assertEquals(1_000L + 10_625L, wide.heardAtMs)   // the third quarter
        val two = feed.onLine("10.00,10.40,AA:BB:CC:DD:EE:02,1,-70,-95,1,", 12_100L)!!
        assertEquals(1_000L + 10_067L, two.heardAtMs)    // the first third of a 0.4 s look
        assertEquals(-78, two.rssi)
    }

    @Test
    fun leftoversBrokenLinesAndReadingsBeforeAnyClockLineAreDropped() {
        val feed = ListenerFeed()
        assertNull(feed.onLine("1.00,1.50,AA:BB:CC:DD:EE:FF,6,-60,-92,6,x", 5_000L))    // no clock line yet
        feed.onLine("#hello,boot=1,now=1.00", 2_000L)
        assertNull(feed.onLine("==> a file name <==", 2_100L))
        assertNull(feed.onLine("1.00,1.50,AA:BB:CC", 2_100L))
        assertNull(feed.onLine("1.00,1.50,AA:BB:CC:DD:EE:FF,6,0,-92,6,x", 2_600L))      // no level
        assertNull(feed.onLine("1.00,1.50,AA:BB:CC:DD:EE:FF,6,-60,-92,6,x", 60_000L))   // a minute old: a leftover
        assertEquals(0L, feed.hearings)
        assertEquals(5L, feed.dropped)
    }

    @Test
    fun aLineWithoutAnEndIsRefusedInsteadOfFillingThePhonesMemory() {
        val good = java.io.StringReader("#now,11.00\r\n101.00,101.60,aa:bb:cc:dd:ee:ff,6,-60,-92,6,name\nlast")
        assertEquals("#now,11.00", ListenerFeed.readLine(good))
        assertEquals("101.00,101.60,aa:bb:cc:dd:ee:ff,6,-60,-92,6,name", ListenerFeed.readLine(good))
        assertEquals("a last line without its end still counts", "last", ListenerFeed.readLine(good))
        assertNull(ListenerFeed.readLine(good))
        // Something else answers on the feed's port and never sends a line end.
        val endless = java.io.StringReader("x".repeat(100_000))
        try {
            ListenerFeed.readLine(endless)
            org.junit.Assert.fail("an endless line must end the connection")
        } catch (e: java.io.IOException) {
            // as it should
        }
    }

    @Test
    fun aNameTheBoxWroteByteForByte_becomesTheNameAPhoneGives() {
        val feed = ListenerFeed()
        feed.onLine("#hello,boot=1,now=100.00", 500_000L)
        feed.onLine("#look,101.00,101.60,6", 501_700L)
        fun name(written: String) = feed.onLine("101.00,101.60,aa:bb:cc:dd:ee:ff,6,-60,-92,6,$written", 501_700L)!!.name
        // A hidden network that sends zeros for its name. A phone gives an empty name for it and the app's rules read
        // it as hidden; left as the box writes it, they took it for a name someone had typed.
        assertEquals("", name("\\x00\\x00\\x00\\x00\\x00\\x00"))
        assertEquals("", name(""))
        assertEquals("caf\u00e9 1", name("caf\\xc3\\xa9 1"))
        assertEquals("a\\b ", name("a\\x5cb\\x20"))
        assertEquals("plain name", name("plain name"))
        assertEquals("not \\xzz an escape", name("not \\xzz an escape"))
    }
}
