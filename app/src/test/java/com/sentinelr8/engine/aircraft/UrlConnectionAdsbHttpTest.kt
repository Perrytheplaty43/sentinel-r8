package com.sentinelr8.engine.aircraft

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.ServerSocket
import java.util.Collections
import java.util.Locale

/** The real java.net client against a throwaway loopback HTTP/1.1 server (no network). */
class UrlConnectionAdsbHttpTest {

    private class Request(val path: String, val headers: Map<String, String>)

    /** One canned response per connection; headers are lower-cased. */
    private class TinyHttpServer(private val respond: (Request) -> String) : AutoCloseable {
        private val server = ServerSocket(0)
        val port: Int get() = server.localPort
        val requests: MutableList<Request> = Collections.synchronizedList(mutableListOf())

        init {
            Thread {
                while (!server.isClosed) {
                    val socket = try { server.accept() } catch (e: IOException) { break }
                    try {
                        socket.use { s ->
                            s.soTimeout = 5_000
                            val reader = s.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                            val requestLine: String = reader.readLine() ?: return@use Unit
                            val headers = LinkedHashMap<String, String>()
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                                val i = line.indexOf(':')
                                if (i > 0) headers[line.substring(0, i).trim().lowercase(Locale.US)] = line.substring(i + 1).trim()
                            }
                            val req = Request(requestLine.split(' ').getOrElse(1) { "/" }, headers)
                            requests += req
                            val out = s.getOutputStream()
                            out.write(respond(req).toByteArray(Charsets.ISO_8859_1))
                            out.flush()
                        }
                    } catch (e: IOException) {
                        // Client gave up (e.g. body cap): next connection.
                    }
                }
            }.apply { isDaemon = true; start() }
        }

        override fun close() = server.close()
    }

    private val servers = mutableListOf<TinyHttpServer>()

    private fun server(respond: (Request) -> String) = TinyHttpServer(respond).also { servers += it }

    @After
    fun tearDown() = servers.forEach { it.close() }

    private fun response(code: Int, body: String = "", extra: String = "", contentLength: Boolean = true): String =
        "HTTP/1.1 $code X\r\n" +
            (if (contentLength) "Content-Length: ${body.toByteArray(Charsets.ISO_8859_1).size}\r\n" else "") +
            "Content-Type: application/json\r\nConnection: close\r\n$extra\r\n$body"

    private val key = AdsbAircraftClient.API_KEY_HEADER

    @Test
    fun theApiKeyIsDroppedWhenARedirectLeavesTheHost() {
        lateinit var srv: TinyHttpServer
        srv = server { req ->
            when (req.path) {
                "/a" -> response(302, extra = "Location: http://localhost:${srv.port}/b\r\n")
                else -> response(200, """{"ac":[],"msg":"No error"}""")
            }
        }
        val r = UrlConnectionAdsbHttp().get("http://127.0.0.1:${srv.port}/a", mapOf(key to "secret", "User-Agent" to "t"))
        assertEquals(200, r.code)
        assertEquals("""{"ac":[],"msg":"No error"}""", r.body)
        assertEquals(2, srv.requests.size)
        assertEquals("secret", srv.requests[0].headers[key])
        assertFalse("Key must not follow a redirect to another host", srv.requests[1].headers.containsKey(key))
        assertEquals("t", srv.requests[1].headers["user-agent"])
    }

    @Test
    fun theApiKeyIsKeptOnASameHostRedirect() {
        lateinit var srv: TinyHttpServer
        srv = server { req ->
            if (req.path == "/a") response(301, extra = "Location: /b\r\n") else response(200, """{"ac":[]}""")
        }
        val r = UrlConnectionAdsbHttp().get("http://127.0.0.1:${srv.port}/a", mapOf(key to "secret"))
        assertEquals(200, r.code)
        assertEquals("secret", srv.requests[1].headers[key])
    }

    @Test
    fun aRedirectLoopEndsInsteadOfSpinning() {
        val srv = server { response(302, extra = "Location: /again\r\n") }
        val r = UrlConnectionAdsbHttp().get("http://127.0.0.1:${srv.port}/a", emptyMap())
        assertEquals(302, r.code)
        assertEquals(UrlConnectionAdsbHttp.MAX_REDIRECTS + 1, srv.requests.size)
    }

    @Test
    fun rateLimitCarriesRetryAfterAndSkipsTheErrorBody() {
        val srv = server { response(429, "<html>slow down</html>", extra = "Retry-After: 120\r\n") }
        val r = UrlConnectionAdsbHttp().get("http://127.0.0.1:${srv.port}/v2/point/1/2/5", emptyMap())
        assertEquals(429, r.code)
        assertEquals(120L, r.retryAfterSec)
        assertEquals("", r.body)
    }

    @Test
    fun anOversizedBodyIsNotBuffered() {
        val big = "{\"ac\":[" + "x".repeat(5_000) + "]}"
        val declared = server { response(200, big) }
        val r1 = UrlConnectionAdsbHttp(maxBodyBytes = 1_000).get("http://127.0.0.1:${declared.port}/", emptyMap())
        assertEquals(200, r1.code)
        assertEquals("Declared too large: not read", "", r1.body)

        val undeclared = server { response(200, big, contentLength = false) }
        val r2 = UrlConnectionAdsbHttp(maxBodyBytes = 1_000).get("http://127.0.0.1:${undeclared.port}/", emptyMap())
        assertEquals("Streamed past the cap: dropped", "", r2.body)

        val ok = server { response(200, """{"ac":[]}""") }
        val r3 = UrlConnectionAdsbHttp(maxBodyBytes = 1_000).get("http://127.0.0.1:${ok.port}/", emptyMap())
        assertEquals("""{"ac":[]}""", r3.body)
        assertNull(r3.retryAfterSec)
        assertTrue(runCatching { AdsbJsonParser.parse(r3.body) }.isSuccess)
    }
}
