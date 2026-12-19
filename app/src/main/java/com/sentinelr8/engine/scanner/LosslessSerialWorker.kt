package com.sentinelr8.engine.scanner

import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Runs tasks one at a time, in the order they were submitted, on a single background thread
 * (pure Kotlin, unit tested).
 *
 * Used to parse BLE advertisements off the main thread. The queue is unbounded on purpose: every
 * packet handed over is parsed and reaches the Raw RF Capture buffer, however dense the traffic.
 * (A bounded, drop-oldest queue would silently thin the capture exactly when it matters.) The
 * thread exits after [idleSeconds] without work and is recreated on demand, so nothing has to be
 * shut down when scanning stops.
 */
class LosslessSerialWorker(threadName: String, idleSeconds: Long = 30L) {
    private val executor = ThreadPoolExecutor(
        1, 1, idleSeconds, TimeUnit.SECONDS, LinkedBlockingQueue()
    ) { runnable -> Thread(runnable, threadName).apply { isDaemon = true } }
        .apply { allowCoreThreadTimeOut(true) }

    /** Tasks waiting to run (diagnostics). */
    val backlog: Int get() = executor.queue.size

    /** Never blocks and never drops. A task that throws does not stop the ones behind it. */
    fun submit(task: () -> Unit) {
        try {
            executor.execute {
                try {
                    task()
                } catch (_: Throwable) {
                    // One malformed packet must not take the worker down.
                }
            }
        } catch (_: RejectedExecutionException) {
            // Only after shutdown(), which nothing calls while scanning.
        }
    }

    /** Test hook: stop accepting work and wait for everything queued to finish. */
    fun drainAndShutdown(timeoutMs: Long): Boolean {
        executor.shutdown()
        return executor.awaitTermination(timeoutMs, TimeUnit.MILLISECONDS)
    }
}
