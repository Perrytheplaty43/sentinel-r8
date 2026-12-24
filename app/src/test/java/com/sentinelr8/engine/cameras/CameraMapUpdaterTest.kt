package com.sentinelr8.engine.cameras

import com.sentinelr8.engine.aircraft.AdsbHttp
import com.sentinelr8.engine.aircraft.AdsbHttpResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/** Positions and ids here are made up (open sea). */
class CameraMapUpdaterTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val day = CameraMapUpdater.DAY_MS
    private val t0 = 1_800_000_000_000L
    private val minute = 60_000L

    /** Well inside the square 10..11 north, 20..21 east. */
    private val lat = 10.5
    private val lon = 20.5
    private val tile = CameraTile(10, 20)

    private fun reply(vararg cameras: Triple<Long, Double, Double>, remark: String? = null) = buildString {
        append("""{"version":0.6,"generator":"Overpass API","osm3s":{"copyright":"ODbL"},"elements":[""")
        append(cameras.joinToString(",") { (id, la, lo) ->
            """{"type":"node","id":$id,"lat":$la,"lon":$lo,"tags":{"man_made":"surveillance","surveillance:type":"ALPR","direction":"270","operator":"Town police"}}"""
        })
        append("]")
        if (remark != null) append(""","remark":"$remark"""")
        append("}")
    }

    private class FakeHttp(var answer: (String) -> AdsbHttpResponse) : AdsbHttp {
        val urls = ArrayList<String>()
        val agents = ArrayList<String?>()
        override fun get(url: String, headers: Map<String, String>): AdsbHttpResponse {
            urls += url
            agents += headers["User-Agent"]
            return answer(url)
        }
    }

    private fun updater(http: AdsbHttp, dir: File = folder.root) =
        CameraMapUpdater(CameraMapStore(dir), http, userAgent = "TestApp/1.0")

    // --- Which squares, and what is asked ---

    @Test
    fun theCarsSquareAndANeighbourOnlyNearAnEdge() {
        assertEquals(listOf(tile), CameraMapSource.tilesNeeded(lat, lon))
        assertEquals(listOf(tile, CameraTile(11, 20)), CameraMapSource.tilesNeeded(10.95, lon))
        assertEquals(listOf(tile, CameraTile(10, 19)), CameraMapSource.tilesNeeded(lat, 20.05))
        assertEquals(
            listOf(tile, CameraTile(9, 20), CameraTile(10, 21), CameraTile(9, 21)),
            CameraMapSource.tilesNeeded(10.01, 20.99)
        )
        assertEquals("south of the equator and west of Greenwich", CameraTile(-34, -71), CameraMapSource.tileOf(-33.2, -70.4))
        assertTrue(CameraMapSource.tilesNeeded(Double.NaN, lon).isEmpty())
        assertEquals(tile, CameraTile.parse(tile.key))
        assertEquals(CameraTile(-34, -71), CameraTile.parse("-34_-71"))
        assertNull(CameraTile.parse("10_20.tmp"))
    }

    @Test
    fun theQuestionNamesTheWholeSquareAndNothingFiner() {
        val http = FakeHttp { AdsbHttpResponse(200, reply(Triple(1L, 10.4, 20.4))) }
        updater(http).update(10.123456, 20.654321, online = true, nowMs = t0)
        val url = http.urls.single()
        assertEquals(CameraMapSource.url(tile), url)
        assertTrue(url.startsWith("https://overpass-api.de/api/interpreter?data="))
        assertFalse("the car's own position is not in it", url.contains("123456") || url.contains("654321"))
        assertTrue(CameraMapSource.query(tile).contains("(10,20,11,21)"))
        assertTrue(CameraMapSource.query(tile).contains("""node["man_made"="surveillance"]["surveillance:type"~"ALPR"]"""))
        assertEquals("TestApp/1.0", http.agents.single())
    }

    // --- Reading a reply ---

    @Test
    fun readsPositionsDirectionOperatorAndMaker() {
        val body = """{"elements":[
            {"type":"node","id":11,"lat":10.1,"lon":20.1,"tags":{"man_made":"surveillance","surveillance:type":"ALPR","direction":"330","manufacturer":"Maker A","operator":"Town police"}},
            {"type":"node","id":12,"lat":10.2,"lon":20.2,"tags":{"surveillance:type":"ALPR;camera","camera:direction":"NE","brand":"Maker B"}},
            {"type":"node","id":13,"lat":10.3,"lon":20.3,"tags":{"surveillance:type":"camera"}},
            {"type":"way","id":14,"tags":{"surveillance:type":"ALPR"}},
            {"type":"node","id":15,"lat":10.5,"lon":20.5,"tags":{"surveillance:type":"ALPR","direction":"forward"}}
        ]}"""
        val cameras = CameraMapSource.parse(body)!!
        assertEquals(listOf(11L, 12L, 15L), cameras.map { it.id })
        assertEquals(listOf(330f), cameras[0].facing)
        assertEquals("Town police", cameras[0].operator)
        assertEquals("Maker A", cameras[0].maker)
        assertEquals(listOf(45f), cameras[1].facing)
        assertEquals("Maker B", cameras[1].maker)
        assertTrue(cameras[2].facing.isEmpty())
        assertTrue("an empty square is a good answer", CameraMapSource.parse("""{"elements":[]}""")!!.isEmpty())
    }

    @Test
    fun aReplyThatIsNotTheWholeAnswerIsRefused() {
        assertNull(CameraMapSource.parse("<html>busy</html>"))
        assertNull(CameraMapSource.parse(""))
        assertNull(CameraMapSource.parse("""{"version":0.6}"""))
        // What the service sends when the query ran out of time: 200 OK, a partial list, a remark.
        assertNull(CameraMapSource.parse(reply(Triple(1L, 10.4, 20.4), remark = "runtime error: Query timed out")))
    }

    // --- Keeping the map current ---

    @Test
    fun downloadsOnceThenUsesWhatIsOnThePhone() {
        val http = FakeHttp { AdsbHttpResponse(200, reply(Triple(1L, 10.4, 20.4), Triple(2L, 10.6, 20.6))) }
        val u = updater(http)
        val first = u.update(lat, lon, online = true, nowMs = t0)
        assertTrue(first.changed)
        assertEquals(2, first.map.size)
        assertEquals("2 camera spots stored for this area, updated today.", first.status)

        val second = u.update(lat, lon, online = true, nowMs = t0 + minute)
        assertFalse(second.changed)
        assertEquals("no second download", 1, http.urls.size)

        // The app starts again with no internet: the map is there at once.
        val offline = FakeHttp { throw IOException("offline") }
        val restarted = updater(offline).update(lat, lon, online = false, nowMs = t0 + 2 * day)
        assertEquals(2, restarted.map.size)
        assertEquals("2 camera spots stored for this area, updated 2 days ago.", restarted.status)
        assertTrue(offline.urls.isEmpty())
        assertEquals(1, restarted.map.sitesNear(10.4, 20.4).size)
    }

    @Test
    fun aWeekOldSquareIsFetchedAgainAndTheOldOneKeptIfThatFails() {
        val http = FakeHttp { AdsbHttpResponse(200, reply(Triple(1L, 10.4, 20.4))) }
        val u = updater(http)
        u.update(lat, lon, online = true, nowMs = t0)
        u.update(lat, lon, online = true, nowMs = t0 + 6 * day)
        assertEquals("not yet a week old", 1, http.urls.size)

        http.answer = { AdsbHttpResponse(502, "") }
        val failed = u.update(lat, lon, online = true, nowMs = t0 + 8 * day)
        assertEquals("both copies of the service were asked", 3, http.urls.size)
        assertEquals("the old map is still in use", 1, failed.map.size)
        assertFalse(failed.changed)
        assertEquals(
            "1 camera spot stored for this area, updated 8 days ago. An update is due: the map service is busy (502).",
            failed.status
        )

        http.answer = { AdsbHttpResponse(200, reply(Triple(1L, 10.4, 20.4), Triple(3L, 10.7, 20.7))) }
        val later = u.update(lat, lon, online = true, nowMs = t0 + 8 * day + 6 * minute)
        assertTrue(later.changed)
        assertEquals(2, later.map.size)
        assertEquals("2 camera spots stored for this area, updated today.", later.status)
    }

    @Test
    fun failuresAreRetriedLessAndLessOften() {
        val http = FakeHttp { AdsbHttpResponse(504, "") }
        val u = updater(http)
        val first = u.update(lat, lon, online = true, nowMs = t0)
        assertEquals("No cameras stored for this area yet: the map service is busy (504). It will try again.", first.status)
        assertEquals(0, first.map.size)
        // Asked every minute for a day: rounds 1, 2, 4 ... 256 minutes apart, then never more
        // often than every 6 hours.
        var t = t0
        repeat(24 * 60) { t += minute; u.update(lat, lon, online = true, nowMs = t) }
        assertEquals("twelve rounds in a day, each asking both copies of the service once", 24, http.urls.size)
        assertEquals(12, http.urls.count { it.startsWith(CameraMapSource.ENDPOINTS[0]) })
        assertEquals(12, http.urls.count { it.startsWith(CameraMapSource.ENDPOINTS[1]) })

        http.answer = { throw IOException("reset") }
        val thrown = updater(http, folder.newFolder()).update(lat, lon, online = true, nowMs = t0)
        assertEquals("No cameras stored for this area yet: no answer. It will try again.", thrown.status)

        http.answer = { AdsbHttpResponse(200, reply(Triple(1L, 10.4, 20.4), remark = "runtime error: Query timed out")) }
        val partial = updater(http, folder.newFolder()).update(lat, lon, online = true, nowMs = t0)
        assertEquals(0, partial.map.size)
        assertEquals("No cameras stored for this area yet: the answer was incomplete. It will try again.", partial.status)
    }

    @Test
    fun whenTheFirstServiceIsBusyTheSecondIsAsked() {
        val http = FakeHttp { url ->
            if (url.startsWith(CameraMapSource.ENDPOINTS[0])) AdsbHttpResponse(502, "")
            else AdsbHttpResponse(200, reply(Triple(1L, 10.4, 20.4)))
        }
        val state = updater(http).update(lat, lon, online = true, nowMs = t0)
        assertEquals(1, state.map.size)
        assertEquals("1 camera spot stored for this area, updated today.", state.status)
        assertEquals(listOf(CameraMapSource.url(tile), CameraMapSource.url(tile, CameraMapSource.ENDPOINTS[1])), http.urls)
        assertTrue(CameraMapSource.ENDPOINTS.all { it.startsWith("https://") })
    }

    @Test
    fun withNoInternetItSaysSoAndAsksNothing() {
        val http = FakeHttp { AdsbHttpResponse(200, reply()) }
        val state = updater(http).update(lat, lon, online = false, nowMs = t0)
        assertEquals("No cameras stored for this area yet: no internet. It will try again.", state.status)
        assertTrue(http.urls.isEmpty())
    }

    @Test
    fun nearAnEdgeTheNeighbourIsFetchedTooButNeverBackToBack() {
        val http = FakeHttp { url ->
            val inOwn = url == CameraMapSource.url(tile)
            AdsbHttpResponse(200, if (inOwn) reply(Triple(1L, 10.99, 20.5)) else reply(Triple(2L, 11.01, 20.5)))
        }
        val u = updater(http)
        val a = u.update(10.98, lon, online = true, nowMs = t0)
        assertEquals(1, a.map.size)
        assertEquals(1, u.update(10.98, lon, online = true, nowMs = t0 + 10_000L).map.size)
        assertEquals("one download, then a pause", 1, http.urls.size)
        val b = u.update(10.98, lon, online = true, nowMs = t0 + minute)
        assertEquals(listOf(CameraMapSource.url(tile), CameraMapSource.url(CameraTile(11, 20))), http.urls)
        assertTrue(b.changed)
        assertEquals("both sides of the line", 2, b.map.sitesNear(11.0, lon).size)
    }

    @Test
    fun switchingOffForgetsTheMapInMemoryButNotOnThePhone() {
        val http = FakeHttp { AdsbHttpResponse(200, reply(Triple(1L, 10.4, 20.4))) }
        val u = updater(http)
        u.update(lat, lon, online = true, nowMs = t0)
        u.reset()
        val again = u.update(lat, lon, online = false, nowMs = t0 + minute)
        assertEquals(1, again.map.size)
        assertTrue(again.changed)
        assertEquals(1, http.urls.size)
    }

    // --- The files ---

    @Test
    fun aSquareSurvivesBeingWrittenAndReadAndOldSquaresAreCleared() {
        val store = CameraMapStore(folder.root)
        assertNull(store.read(tile))
        val saved = SavedCameraTile(t0, listOf(MapCamera(5, 10.4, 20.4, facing = listOf(90f, 270f), operator = "Town police")))
        assertTrue(store.write(tile, saved))
        assertEquals(saved, store.read(tile))
        assertTrue(store.write(tile, saved.copy(fetchedAtMs = t0 + 1)))
        assertEquals(t0 + 1, store.read(tile)!!.fetchedAtMs)

        File(folder.root, "${tile.key}.json").writeText("not json")
        assertNull("a damaged file is no data, not a crash", store.read(tile))

        for (i in 0 until 20) store.write(CameraTile(30, i), saved)
        store.write(tile, saved)
        store.prune(keep = setOf(tile), maxTiles = 4)
        assertNotNull(store.read(tile))
        assertEquals(4, folder.root.listFiles { f -> f.name.endsWith(".json") }!!.size)
    }

    /**
     * A real reply saved to a file, named by SENTINEL_CAMERA_REPLY. Not run otherwise: the data is
     * OpenStreetMap's and is not kept in this repository.
     */
    @Test
    fun replayOfARealReply() {
        val path = System.getenv("SENTINEL_CAMERA_REPLY") ?: return
        val body = File(path).readText()
        val t = System.nanoTime()
        val cameras = CameraMapSource.parse(body)
        val parseMs = (System.nanoTime() - t) / 1_000_000
        assertNotNull("the reply parses", cameras)
        cameras!!
        val t2 = System.nanoTime()
        val map = CameraMap(cameras)
        val buildMs = (System.nanoTime() - t2) / 1_000_000
        val mid = cameras[cameras.size / 2]
        val t3 = System.nanoTime()
        var found = 0
        repeat(1_000) { found = map.sitesNear(mid.latitude, mid.longitude, radiusM = 1_000.0).size }
        val lookupUs = (System.nanoTime() - t3) / 1_000 / 1_000
        println(
            "CAMERA REPLAY: ${body.length / 1024} KB, ${cameras.size} cameras, ${map.size} spots after merging; " +
                "facing known for ${cameras.count { it.facing.isNotEmpty() }}, operator for ${cameras.count { it.operator != null }}, " +
                "maker for ${cameras.count { it.maker != null }}; parse $parseMs ms, index $buildMs ms, " +
                "one lookup $lookupUs microseconds ($found spots within 1 km of a camera in the middle of the list)"
        )
        assertTrue(cameras.isNotEmpty())
    }
}
