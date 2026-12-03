package com.premraj.safeshake.tracking

import android.content.Context
import com.premraj.safeshake.BuildConfig
import com.premraj.safeshake.core.EmergencyLocationManager
import kotlinx.coroutines.*

class LiveTrackingController(private val context: Context, private val scope: CoroutineScope) {
    private val store = TrackingStore(context)
    private var reader: String? = null
    private var job: Job? = null

    fun start(endpoint: String): String? {
        val valid = TrackingPolicy.endpoint(endpoint, BuildConfig.DEBUG) ?: return null
        val session = TrackingSession(valid, TrackingPolicy.token(), TrackingPolicy.token(), System.currentTimeMillis() + TrackingPolicy.SESSION_MS)
        // Claim ownership before exposing the new row to a concurrent recovery worker.
        TrackingRuntime.activeReader = session.reader
        try { store.add(session) } catch (_: Exception) {
            if (TrackingRuntime.activeReader == session.reader) TrackingRuntime.activeReader = null
            TrackingRuntime.status.value = TrackingStatus("Live sharing could not start: retry storage unavailable.")
            return null
        }
        reader = session.reader
        TrackingRuntime.status.value = TrackingStatus("Connecting live sharing… Link activates when internet is available.", session.viewLink)
        TrackingRetryWorker.ensureRecovery(context)
        TrackingRetryWorker.enqueue(context, delayed = true)
        job = scope.launch {
            val api = TrackingApi()
            var failures = 0
            var created = false
            while (isActive && TrackingRuntime.activeReader == session.reader) {
                if (System.currentTimeMillis() >= session.expiresAt) {
                    TrackingRuntime.status.value = TrackingStatus("Live link expired after 2 hours. SOS alarms remain active.")
                    end("stopped", report = false)
                    break
                }
                try {
                    val fix = EmergencyLocationManager(context).getBestLocation()
                    ensureActive()
                    if (fix != null && TrackingPolicy.usableFix(fix.timestampEpochMs, System.currentTimeMillis())) store.queue(session.reader, fix)
                    val saved = store.sessions().firstOrNull { it.reader == session.reader } ?: break
                    if (!created) {
                        val remote = api.create(saved)
                        if (remote.getString("state") != "active") { end("stopped"); break }
                        created = true
                    }
                    ensureActive()
                    // Re-read after network suspension: stop wins over any queued point.
                    val pending = store.sessions().firstOrNull { it.reader == session.reader && it.state == "active" } ?: break
                    if (pending.point != null && TrackingPolicy.usableFix(pending.point.timestampEpochMs, System.currentTimeMillis())) api.update(pending)
                    ensureActive()
                    val remote = api.view(pending)
                    if (remote.getString("state") != "active") { end("stopped"); break }
                    failures = 0
                    TrackingRuntime.status.value = TrackingStatus(if (fix == null) "Live link connected. No new location fix; last position may be stale." else "Live sharing connected. Location updated; link expires in 2 hours.", session.viewLink, remote.optLong("acknowledgedAt", 0))
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (error: TrackingHttpError) {
                    if (error.status in listOf(400, 401, 409, 410)) {
                        TrackingRuntime.status.value = TrackingStatus("Live sharing unavailable. Check the server configuration; the SOS alert continues.")
                        end("stopped", report = false); break
                    }
                    failures++
                    TrackingRuntime.status.value = TrackingStatus("Live update pending. Connection unavailable; keeping only the latest fix.", session.viewLink)
                } catch (_: Exception) {
                    failures++
                    TrackingRuntime.status.value = TrackingStatus("Live update pending. Connection unavailable; keeping only the latest fix.", session.viewLink)
                }
                delay(if (failures == 0) 20_000L else (10_000L * (1L shl failures.coerceAtMost(4))).coerceAtMost(120_000L))
            }
        }
        return session.viewLink
    }

    fun end(state: String, report: Boolean = true) {
        val id = reader ?: return
        reader = null
        // Persist stop before cancelling I/O. A late update cannot reopen an ended backend session.
        var stored = true
        try { store.end(id, state) } catch (_: Exception) {
            stored = false
            TrackingRuntime.status.value = TrackingStatus("Sharing stopped locally. Could not save remote closure; link expires within 2 hours.")
        }
        if (TrackingRuntime.activeReader == id) TrackingRuntime.activeReader = null
        job?.cancel(); job = null
        if (report && stored) TrackingRuntime.status.value = TrackingStatus("Sharing stopped on this phone. Remote ${if (state == "safe") "‘I’m safe’ update" else "closure"} pending; reconnect to finish.")
        TrackingRetryWorker.enqueue(context)
    }
}
