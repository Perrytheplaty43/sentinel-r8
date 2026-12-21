package com.sentinelr8.engine.scanner

import com.sentinelr8.engine.diagnostics.RawBleRecord
import com.sentinelr8.engine.diagnostics.RawRfRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch

class LosslessSerialWorkerTest {

    @Test
    fun everyTaskRunsInOrderEvenWhenTheProducerIsFarAhead() {
        // BLE parsing moved off the main thread. The hand-off must not drop packets when the
        // parser falls behind, or the Raw RF Capture would be thinned in heavy traffic.
        val worker = LosslessSerialWorker("test-parse")
        val gate = CountDownLatch(1)
        val seen = ArrayList<Int>(50_000)
        worker.submit { gate.await() }
        repeat(50_000) { i -> worker.submit { seen.add(i) } }
        assertTrue("Work piles up instead of being dropped", worker.backlog >= 49_000)
        gate.countDown()
        assertTrue(worker.drainAndShutdown(30_000L))
        assertEquals(50_000, seen.size)
        assertEquals((0 until 50_000).toList(), seen)
    }

    @Test
    fun aTaskThatThrowsDoesNotStopTheOnesBehindIt() {
        val worker = LosslessSerialWorker("test-parse")
        var ran = 0
        worker.submit { error("malformed packet") }
        repeat(100) { worker.submit { ran++ } }
        assertTrue(worker.drainAndShutdown(10_000L))
        assertEquals(100, ran)
    }

    @Test
    fun workSubmittedAfterTheIdleThreadExitedStillRunsInOrder() {
        // The thread exits when idle (no shutdown needed when scanning stops) and must come back.
        val worker = LosslessSerialWorker("test-idle", idleSeconds = 1L)
        val seen = java.util.Collections.synchronizedList(ArrayList<Int>())
        repeat(10) { i -> worker.submit { seen.add(i) } }
        Thread.sleep(1_600L)
        repeat(10) { i -> worker.submit { seen.add(10 + i) } }
        assertTrue(worker.drainAndShutdown(10_000L))
        assertEquals((0 until 20).toList(), seen.toList())
    }

    @Test
    fun aBurstOfPacketsReachesTheRawCaptureBufferComplete() {
        val worker = LosslessSerialWorker("test-parse")
        val recorder = RawRfRecorder()
        val gate = CountDownLatch(1)
        worker.submit { gate.await() }
        // 30,000 packets inside one second, each stamped with its arrival time (not parse time).
        repeat(30_000) { i ->
            val arrivedMs = 1_000_000L + i / 30
            worker.submit {
                recorder.add(
                    RawBleRecord(
                        tsMs = arrivedMs, address = "AA:BB:CC:00:00:01", rssi = -70, name = null,
                        isRandomAddress = null, txPowerDbm = null, primaryPhy = null, connectable = null,
                        serviceUuids = emptyList(), manufacturerData = emptyList(), serviceData = emptyList(),
                        rawAdvertisement = null
                    )
                )
            }
        }
        gate.countDown()
        assertTrue(worker.drainAndShutdown(30_000L))
        assertEquals(30_000, recorder.size())
        val snapshot = recorder.snapshot(nowMs = 1_001_000L)
        assertEquals(30_000, snapshot.size)
        assertEquals(snapshot.map { it.tsMs }.sorted(), snapshot.map { it.tsMs })
    }
}
