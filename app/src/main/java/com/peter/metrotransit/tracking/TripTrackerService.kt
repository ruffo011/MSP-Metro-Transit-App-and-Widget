package com.peter.metrotransit.tracking

import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import com.peter.metrotransit.data.NexTripApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service that polls NexTrip for one trip, keeps the ongoing notification current,
 * and posts an alert when the time moves. Stops itself once the trip has departed.
 */
class TripTrackerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var pollJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            finish()
            return START_NOT_STICKY
        }
        val trip = intent?.getStringExtra(EXTRA_TRIP)
            ?.let { runCatching { NexTripApi.json.decodeFromString(TrackedTrip.serializer(), it) }.getOrNull() }
        if (trip == null) {
            finish()
            return START_NOT_STICKY
        }

        Notifications.ensureChannels(this)
        try {
            ServiceCompat.startForeground(
                this,
                Notifications.ID_ONGOING,
                Notifications.ongoing(this, trip),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                } else {
                    0
                },
            )
        } catch (e: Exception) {
            // e.g. Android refused a background restart; give up rather than crash.
            finish()
            return START_NOT_STICKY
        }
        TripTracker.publish(trip)
        acquireWakeLock()
        pollJob?.cancel()
        pollJob = scope.launch { poll(trip) }
        // If Android kills the service, restart it with the same trip.
        return START_REDELIVER_INTENT
    }

    private suspend fun poll(initial: TrackedTrip) {
        var trip = initial
        val manager = getSystemService(NotificationManager::class.java)
        while (scope.isActive) {
            val now = System.currentTimeMillis() / 1000
            if (now - trip.startedAt > MAX_TRACKING_SEC) {
                finish()
                return
            }

            val departures = try {
                NexTripApi.departuresFor(trip.stop).departures
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }

            if (departures == null) {
                // A network failure isn't evidence the trip vanished; just say so and retry.
                manager.notify(
                    Notifications.ID_ONGOING,
                    Notifications.ongoing(this, trip, problem = "Can't reach Metro Transit, retrying…"),
                )
            } else {
                val (next, outcome) = evaluate(trip, departures.find { it.tripId == trip.tripId }, now)
                trip = next
                TripTracker.publish(trip)
                when (outcome) {
                    Outcome.Departed -> {
                        Notifications.departed(this, trip)
                        finish()
                        return
                    }
                    is Outcome.Alert -> Notifications.timeChanged(this, trip, outcome.deltaMin)
                    Outcome.MaybeCancelled -> Notifications.maybeCancelled(this, trip)
                    Outcome.Update -> Unit
                }
                manager.notify(Notifications.ID_ONGOING, Notifications.ongoing(this, trip))
            }
            delay(POLL_MS)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MetroTransit:trip-tracking")
            .apply { acquire(MAX_TRACKING_SEC * 1000) }
    }

    private fun finish() {
        pollJob?.cancel()
        TripTracker.publish(null)
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        TripTracker.publish(null)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_TRIP = "trip"
        const val ACTION_STOP = "com.peter.metrotransit.STOP_TRACKING"
        private const val POLL_MS = 30_000L
        private const val MAX_TRACKING_SEC = 3 * 60 * 60L
    }
}
