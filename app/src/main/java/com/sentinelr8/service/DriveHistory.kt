package com.sentinelr8.service

import android.util.Log
import com.sentinelr8.data.SentinelRepository
import com.sentinelr8.domain.model.DetectedThreat
import com.sentinelr8.domain.model.SentinelSettings
import com.sentinelr8.engine.r8.R8Encounter
import com.sentinelr8.engine.r8.R8EncounterTracker
import com.sentinelr8.engine.trip.TrackPoint
import com.sentinelr8.engine.trip.TripRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * The optional history a drive leaves behind: the trip breadcrumb (trip recorder), R8 alert
 * encounters (R8 hotspot memory or trip recorder) and delivered police reports (report memory).
 * Called from the 1 s scan tick. Database writes go through one queue, so a trip's points are
 * written after the trip row they belong to, and its end after its last points.
 */
internal class DriveHistory(scope: CoroutineScope, private val repo: () -> SentinelRepository?) {
    private val queue = Channel<Pair<String, suspend (SentinelRepository) -> Unit>>(Channel.UNLIMITED)
    /** Only touched by the queue's consumer. */
    private var tripId: Long? = null

    init {
        scope.launch {
            for ((what, block) in queue) {
                val r = repo() ?: continue
                runCatching { block(r) }.onFailure { Log.w(TAG, "$what failed", it) }
            }
        }
    }
    private var recorder: TripRecorder? = null
    private val buffer = mutableListOf<TrackPoint>()
    private var lastFlushMs = 0L
    private val r8Tracker = R8EncounterTracker()
    private val crowdSavedAt = HashMap<String, Long>()

    @Synchronized
    fun onTick(
        settings: SentinelSettings,
        lat: Double?,
        lng: Double?,
        speedMph: Float,
        headingDeg: Float?,
        gpsFresh: Boolean,
        nowMs: Long,
        activeThreats: List<DetectedThreat>,
        crowdAlerts: List<DetectedThreat>
    ) {
        if (settings.tripRecorderEnabled) {
            val rec = recorder ?: TripRecorder().also {
                recorder = it
                lastFlushMs = nowMs
                write("Trip start") { r -> tripId = r.startTrip(nowMs) }
            }
            if (gpsFresh && lat != null && lng != null) {
                rec.offer(TrackPoint(nowMs, lat, lng, speedMph, headingDeg))?.let { buffer += it }
            }
            if (buffer.isNotEmpty() && nowMs - lastFlushMs >= FLUSH_MS) flushPoints(nowMs)
        } else if (recorder != null) {
            finishTrip(nowMs)
        }

        val r8 = activeThreats.filter { it.source == com.sentinelr8.domain.model.SignalSource.UNIDEN_R8 }
        val confirmed = r8.filter { it.enforcementCorroborated }.mapTo(HashSet()) { it.id }
        val closed = r8Tracker.update(r8, nowMs, lat.takeIf { gpsFresh }, lng.takeIf { gpsFresh }, headingDeg, speedMph, confirmed)
        if (settings.r8HotspotMemoryEnabled || settings.tripRecorderEnabled) saveR8(closed)

        if (settings.crowdReportMemoryEnabled) {
            val due = crowdAlerts.filter { a ->
                !a.id.startsWith("TEST:") && (crowdSavedAt[a.macOrId]?.let { nowMs - it >= CROWD_RESAVE_MS } ?: true)
            }
            if (due.isNotEmpty()) {
                due.forEach { crowdSavedAt[it.macOrId] = nowMs }
                write("Report memory") { r -> r.rememberCrowdReports(due, nowMs) }
            }
            if (crowdSavedAt.size > 500) crowdSavedAt.entries.removeAll { nowMs - it.value > 10 * CROWD_RESAVE_MS }
        }
    }

    /** Scanning stopped: the trip ends and open R8 encounters are kept. */
    @Synchronized
    fun stop(settings: SentinelSettings, nowMs: Long) {
        finishTrip(nowMs)
        val open = r8Tracker.flush()
        if (settings.r8HotspotMemoryEnabled || settings.tripRecorderEnabled) saveR8(open)
        crowdSavedAt.clear()
    }

    private fun saveR8(list: List<R8Encounter>) {
        if (list.isNotEmpty()) write("R8 history") { r -> r.addR8Encounters(list) }
    }

    private fun flushPoints(nowMs: Long) {
        val pts = buffer.toList()
        buffer.clear()
        lastFlushMs = nowMs
        write("Trip points") { r -> tripId?.let { r.addTrackPoints(it, pts) } }
    }

    private fun finishTrip(nowMs: Long) {
        val rec = recorder ?: return
        recorder = null
        val pts = buffer.toList()
        buffer.clear()
        write("Trip end") { r ->
            val id = tripId ?: return@write
            r.addTrackPoints(id, pts)
            r.finishTrip(id, nowMs, rec.distanceMeters, rec.maxSpeedMph, rec.pointCount)
            tripId = null
        }
    }

    private fun write(what: String, block: suspend (SentinelRepository) -> Unit) {
        queue.trySend(what to block)
    }

    companion object {
        private const val TAG = "DriveHistory"
        const val FLUSH_MS = 30_000L
        const val CROWD_RESAVE_MS = 30_000L
    }
}
