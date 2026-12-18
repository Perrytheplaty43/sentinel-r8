package com.sentinelr8.engine.r8

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * Guards the one-way rule: the app can send the R8 exactly one command, Mute, and nothing that
 * could unmute it or change its stored state (mute memory, marks, settings).
 */
class R8OutboundCommandTest {

    @Test
    fun theOnlyPayloadIsMute() {
        val payload = R8Commands.muteAlertPayload()
        assertArrayEquals("BTreqMUTE:1".toByteArray(StandardCharsets.US_ASCII), payload)
        // A fresh copy each time: no caller can alter what is sent next.
        payload[payload.size - 1] = '0'.code.toByte()
        assertNotSame(payload, R8Commands.muteAlertPayload())
        assertArrayEquals("BTreqMUTE:1".toByteArray(StandardCharsets.US_ASCII), R8Commands.muteAlertPayload())
    }

    @Test
    fun noOtherR8CommandExistsInTheAppSources() {
        val mainDir = File("src/main")
        assertTrue("run from the app module: ${mainDir.absolutePath}", mainDir.isDirectory)
        // Any R8 command, in code or comments: BTreq + 4-letter verb + ':' + arguments.
        val command = Regex("BTreq[A-Za-z]{4}:[^\"\\s`]*")
        val found = mainDir.walkTopDown()
            .filter { it.isFile && (it.extension == "kt" || it.extension == "java" || it.extension == "xml") }
            .flatMap { f -> command.findAll(f.readText()).map { it.value }.toList() }
            .toList()
        assertEquals("exactly one R8 command in the app, the Mute request: $found", listOf("BTreqMUTE:1"), found)
    }
}
