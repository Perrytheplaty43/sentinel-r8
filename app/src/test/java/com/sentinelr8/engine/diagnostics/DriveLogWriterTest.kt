package com.sentinelr8.engine.diagnostics

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

/** Runs the real writer coroutine against a temp folder. */
class DriveLogWriterTest {

    private fun text(dir: java.io.File): String =
        DriveLogWriter.logFiles(dir).singleOrNull()?.readText().orEmpty()

    @Test
    fun linesReachTheFileWhileRunningAndTheQueuedTailIsWrittenOnStop() = runBlocking {
        val dir = Files.createTempDirectory("drivelog").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val writer = DriveLogWriter(dir)
            writer.start(scope)
            assertTrue(writer.isRunning)
            writer.enqueue("first,1")
            // Flushed within the flush interval while the writer keeps running (no stop needed).
            withTimeout(10_000) { while (!text(dir).contains("first,1")) delay(25) }

            repeat(500) { writer.enqueue("line,$it") }
            // Let the writer take them (a line handed to a receive that is cancelled before it is
            // dispatched is dropped by coroutines' prompt cancellation); they now sit unflushed in
            // the buffer, well inside the 2 s flush interval, so stop() must write them out.
            delay(300)
            writer.stop()
            scope.coroutineContext[Job]!!.children.toList().forEach { it.join() }

            val lines = DriveLogWriter.logFiles(dir).single().readLines()
            assertEquals(DriveLogFormat.HEADER, lines.first())
            assertEquals("Header once, then every line in order", 502, lines.size)
            assertEquals((0 until 500).map { "line,$it" }, lines.drop(2))
            assertEquals("line,499", lines.last())
        } finally {
            scope.cancel()
            dir.deleteRecursively()
        }
    }

    @Test
    fun aRestartAppendsToTodaysFileWithoutASecondHeader() = runBlocking {
        val dir = Files.createTempDirectory("drivelog").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val writer = DriveLogWriter(dir)
            writer.start(scope)
            writer.enqueue("a,1")
            delay(200)
            writer.stop()
            writer.start(scope)
            writer.enqueue("b,2")
            delay(200)
            writer.stop()
            scope.coroutineContext[Job]!!.children.toList().forEach { it.join() }

            val lines = DriveLogWriter.logFiles(dir).single().readLines()
            assertEquals(listOf(DriveLogFormat.HEADER, "a,1", "b,2"), lines)
        } finally {
            scope.cancel()
            dir.deleteRecursively()
        }
    }
}
