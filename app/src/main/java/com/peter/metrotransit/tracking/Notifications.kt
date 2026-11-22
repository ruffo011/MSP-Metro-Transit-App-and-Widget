package com.peter.metrotransit.tracking

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.peter.metrotransit.R
import com.peter.metrotransit.ui.MainActivity
import java.util.Date
import kotlin.math.abs

object Notifications {
    private const val CHANNEL_TRACKING = "tracking"
    private const val CHANNEL_CHANGES = "changes"
    const val ID_ONGOING = 1
    private const val ID_ALERT = 2
    private const val ID_DONE = 3

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_TRACKING, "Trip tracking", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Ongoing live time for the trip you're tracking"
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_CHANGES, "Time changes", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alerts when a tracked trip's time moves"
                enableVibration(true)
            },
        )
    }

    fun ongoing(
        context: Context,
        trip: TrackedTrip,
        chipMode: ChipMode = ChipMode.COUNTDOWN,
        problem: String? = null,
    ): Notification {
        val timeFormat = DateFormat.getTimeFormat(context)
        val other = ChipMode.entries.first { it != chipMode }
        return NotificationCompat.Builder(context, CHANNEL_TRACKING)
            // Android 16+ shows promoted ongoing notifications as a chip in the status bar.
            .setRequestPromotedOngoing(true)
            // Without short text, the chip shows the countdown chronometer below, ticking each second.
            .setShortCriticalText(
                if (chipMode == ChipMode.ARRIVAL_TIME) timeFormat.format(Date(trip.lastTime * 1000)) else null,
            )
            .setSmallIcon(R.drawable.ic_stat_transit)
            .setContentTitle("${trip.route} → ${trip.destination}")
            .setContentText(problem ?: trip.statusLine(timeFormat))
            .setSubText(trip.stopName)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(true)
            .setWhen(trip.lastTime * 1000)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setContentIntent(openApp(context))
            .addAction(0, "Stop tracking", stopIntent(context))
            .addAction(0, "Chip: ${other.label.lowercase()}", chipIntent(context, other))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    fun timeChanged(context: Context, trip: TrackedTrip, deltaMin: Int) {
        val time = DateFormat.getTimeFormat(context).format(Date(trip.lastTime * 1000))
        val direction = if (deltaMin < 0) "EARLIER" else "later"
        post(
            context, ID_ALERT, CHANNEL_CHANGES,
            title = "${trip.route} to ${trip.destination} now $time",
            text = "${abs(deltaMin)} min $direction · ${trip.stopName}",
        )
    }

    fun maybeCancelled(context: Context, trip: TrackedTrip) {
        post(
            context, ID_ALERT, CHANNEL_CHANGES,
            title = "${trip.route} to ${trip.destination} is no longer listed",
            text = "It may be cancelled. Check the stop · ${trip.stopName}",
        )
    }

    fun departed(context: Context, trip: TrackedTrip) {
        val time = DateFormat.getTimeFormat(context).format(Date(trip.lastTime * 1000))
        post(
            context, ID_DONE, CHANNEL_TRACKING,
            title = "${trip.route} to ${trip.destination} departed",
            text = "Left ${trip.stopName} around $time. Tracking stopped.",
        )
    }

    private fun post(context: Context, id: Int, channel: String, title: String, text: String) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_transit)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .setPriority(
                if (channel == CHANNEL_CHANGES) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW,
            )
            .build()
        try {
            manager.notify(id, notification)
        } catch (e: SecurityException) {
            // Notification permission was revoked; nothing to show.
        }
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun stopIntent(context: Context): PendingIntent = PendingIntent.getService(
        context, 1,
        Intent(context, TripTrackerService::class.java).setAction(TripTrackerService.ACTION_STOP),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun chipIntent(context: Context, mode: ChipMode): PendingIntent = PendingIntent.getService(
        context, 2,
        Intent(context, TripTrackerService::class.java)
            .setAction(TripTrackerService.ACTION_SET_CHIP)
            .putExtra(TripTrackerService.EXTRA_CHIP, mode.name),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
