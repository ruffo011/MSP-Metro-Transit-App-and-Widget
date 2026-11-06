package com.peter.metrotransit.data

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar

private const val HOST = "https://svc.metrotransit.org"

/** Client for Metro Transit's public NexTrip v2 API (no key required). */
object NexTripApi {
    private const val BASE = "$HOST/nextrip"

    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    suspend fun routes(): List<Route> = get("$BASE/routes")

    suspend fun directions(routeId: String): List<Direction> = get("$BASE/directions/${enc(routeId)}")

    /** Timepoint stops only; [ScheduleApi.stops] has every stop. */
    suspend fun places(routeId: String, directionId: Int): List<Place> =
        get("$BASE/stops/${enc(routeId)}/$directionId")

    suspend fun departures(routeId: String, directionId: Int, placeCode: String): NexTripResult =
        get("$BASE/${enc(routeId)}/$directionId/${enc(placeCode)}")

    suspend fun departures(stopId: Int): NexTripResult = get("$BASE/$stopId")

    suspend fun departuresFor(favorite: Favorite): NexTripResult {
        val routeId = favorite.routeId
        val directionId = favorite.directionId
        val placeCode = favorite.placeCode
        val stopId = favorite.stopId
        return when {
            routeId != null && directionId != null && placeCode != null ->
                departures(routeId, directionId, placeCode)
            // One line at a stop number: the stop lists every line, so keep just this one.
            stopId != null && routeId != null && directionId != null ->
                departures(stopId).let { result ->
                    result.copy(departures = result.departures.filter {
                        it.routeId == routeId && it.directionId == directionId
                    })
                }
            stopId != null -> departures(stopId)
            else -> throw IllegalArgumentException("Favorite has no stop")
        }
    }
}

/** Metro Transit's Schedule API, which lists every stop on a route (NexTrip lists only timepoints). */
object ScheduleApi {
    private const val BASE = "$HOST/schedule"

    private var urlParams: Map<String, String>? = null

    suspend fun stops(routeId: String, directionId: Int): List<RouteStop> {
        val param = (urlParams ?: get<List<ScheduleRoute>>("$BASE/routes")
            .associate { it.routeId to it.urlParam }
            .also { urlParams = it })[routeId] ?: throw IOException("Route $routeId has no schedule")
        val details: RouteDetails = get("$BASE/routedetails/${enc(param)}")
        // Stops can differ by day, so prefer today's schedule.
        val today = when (Calendar.getInstance().get(Calendar.DAY_OF_WEEK)) {
            Calendar.SATURDAY -> "Saturday"
            Calendar.SUNDAY -> "Sunday"
            else -> "Weekday"
        }
        val timetable = details.schedules
            .sortedByDescending { it.typeName.equals(today, ignoreCase = true) }
            .firstNotNullOfOrNull { s -> s.timetables.find { it.directionId == directionId } }
            ?: throw IOException("No timetable for direction $directionId")
        return get("$BASE/stoplist/${enc(routeId)}/${timetable.scheduleNumber}")
    }
}

private fun enc(segment: String) = Uri.encode(segment)

private suspend inline fun <reified T> get(url: String): T = withContext(Dispatchers.IO) {
    val conn = URL(url).openConnection() as HttpURLConnection
    try {
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        conn.setRequestProperty("Accept", "application/json")
        val code = conn.responseCode
        if (code !in 200..299) throw IOException("HTTP $code")
        NexTripApi.json.decodeFromString<T>(conn.inputStream.bufferedReader().use { it.readText() })
    } finally {
        conn.disconnect()
    }
}
