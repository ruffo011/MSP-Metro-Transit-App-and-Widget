package com.peter.metrotransit.tracking

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.peter.metrotransit.data.Departure
import com.peter.metrotransit.data.Favorite
import com.peter.metrotransit.data.NexTripApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs
import kotlin.math.roundToInt

/** When to buzz about a time change, measured against the last time we told the user. */
enum class AlertMode(val label: String) {
    ONE_MIN("1 min or more, earlier or later"),
    TWO_MIN("2 min or more, earlier or later"),
    EARLIER_ONLY("Only when it gets 1+ min earlier"),
}

/** What the status-bar chip (Android 16 Live Update) shows while tracking. */
enum class ChipMode(val label: String) {
    COUNTDOWN("Time until it arrives"),
    ARRIVAL_TIME("Arrival time"),
}

/** One bus/train trip being followed at one stop. Times are Unix epoch seconds. */
@Serializable
data class TrackedTrip(
    val tripId: String,
    val stop: Favorite,
    val stopName: String,
    val route: String,
    val destination: String,
    /** Departure time when tracking started; NexTrip doesn't expose the original schedule once live. */
    val baselineTime: Long,
    val lastTime: Long,
    /** The time in the most recent alert (or the baseline), so each alert reports what changed since. */
    val lastAlertedTime: Long,
    val live: Boolean,
    val alertMode: AlertMode = AlertMode.ONE_MIN,
    val startedAt: Long,
    val missingPolls: Int = 0,
)

sealed interface Outcome {
    data object Update : Outcome
    /** [deltaMin] is relative to the previously alerted time; negative = earlier. */
    data class Alert(val deltaMin: Int) : Outcome
    data object Departed : Outcome
    data object MaybeCancelled : Outcome
}

const val MISSING_POLLS_BEFORE_CANCEL_ALERT = 3

/**
 * Decides what one poll means for [trip]. [departure] is the trip's entry in the latest
 * response, or null if it wasn't listed. Pure, so it can be unit tested.
 */
fun evaluate(trip: TrackedTrip, departure: Departure?, nowSec: Long): Pair<TrackedTrip, Outcome> {
    if (departure == null) {
        // NexTrip drops a departure once it leaves; vanishing near its time means it went.
        if (nowSec >= trip.lastTime - 60) return trip to Outcome.Departed
        val missing = trip.missingPolls + 1
        val next = trip.copy(missingPolls = missing)
        return next to if (missing == MISSING_POLLS_BEFORE_CANCEL_ALERT) Outcome.MaybeCancelled else Outcome.Update
    }

    val newTime = departure.departureTime
    val updated = trip.copy(lastTime = newTime, live = departure.actual, missingPolls = 0)
    if (nowSec > newTime + 120) return updated to Outcome.Departed

    val diffSec = newTime - trip.lastAlertedTime
    val shouldAlert = when (trip.alertMode) {
        AlertMode.ONE_MIN -> abs(diffSec) >= 60
        AlertMode.TWO_MIN -> abs(diffSec) >= 120
        AlertMode.EARLIER_ONLY -> diffSec <= -60
    }
    return if (shouldAlert) {
        updated.copy(lastAlertedTime = newTime) to Outcome.Alert((diffSec / 60.0).roundToInt())
    } else {
        updated to Outcome.Update
    }
}

/** "6:00 · 2 min later than 5:58 · live GPS" */
fun TrackedTrip.statusLine(timeFormat: DateFormat): String {
    val time = timeFormat.format(Date(lastTime * 1000))
    val diff = ((lastTime - baselineTime) / 60.0).roundToInt()
    val change = when {
        diff > 0 -> "$diff min later than ${timeFormat.format(Date(baselineTime * 1000))}"
        diff < 0 -> "${-diff} min earlier than ${timeFormat.format(Date(baselineTime * 1000))}"
        else -> "no change"
    }
    return listOf(time, change, if (live) "live GPS" else "scheduled").joinToString(" · ")
}

/** Process-wide handle on the tracked trip, so screens can show and stop it. */
object TripTracker {
    private val _state = MutableStateFlow<TrackedTrip?>(null)
    val state: StateFlow<TrackedTrip?> = _state.asStateFlow()

    internal fun publish(trip: TrackedTrip?) {
        _state.value = trip
    }

    fun start(
        context: Context,
        departure: Departure,
        stop: Favorite,
        stopName: String,
        mode: AlertMode,
        chipMode: ChipMode,
    ) {
        val trip = TrackedTrip(
            tripId = departure.tripId,
            stop = stop,
            stopName = stopName,
            route = departure.routeShortName,
            destination = departure.description,
            baselineTime = departure.departureTime,
            lastTime = departure.departureTime,
            lastAlertedTime = departure.departureTime,
            live = departure.actual,
            alertMode = mode,
            startedAt = System.currentTimeMillis() / 1000,
        )
        publish(trip)
        val intent = Intent(context, TripTrackerService::class.java)
            .putExtra(TripTrackerService.EXTRA_TRIP, NexTripApi.json.encodeToString(TrackedTrip.serializer(), trip))
            .putExtra(TripTrackerService.EXTRA_CHIP, chipMode.name)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        publish(null)
        context.startService(Intent(context, TripTrackerService::class.java).setAction(TripTrackerService.ACTION_STOP))
    }
}

private val Context.settingsStore by preferencesDataStore("settings")

class TrackingSettings(context: Context) {
    private val store = context.applicationContext.settingsStore
    private val key = stringPreferencesKey("alert_mode")
    private val chipKey = stringPreferencesKey("chip_mode")

    val alertMode: Flow<AlertMode> = store.data.map { prefs ->
        prefs[key]?.let { runCatching { AlertMode.valueOf(it) }.getOrNull() } ?: AlertMode.ONE_MIN
    }

    val chipMode: Flow<ChipMode> = store.data.map { prefs ->
        prefs[chipKey]?.let { runCatching { ChipMode.valueOf(it) }.getOrNull() } ?: ChipMode.COUNTDOWN
    }

    suspend fun setAlertMode(mode: AlertMode) {
        store.edit { it[key] = mode.name }
    }

    suspend fun setChipMode(mode: ChipMode) {
        store.edit { it[chipKey] = mode.name }
    }
}
