package com.peter.metrotransit.data

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Client for Metro Transit's public NexTrip v2 API (no key required). */
object NexTripApi {
    private const val BASE = "https://svc.metrotransit.org/nextrip"

    val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    suspend fun routes(): List<Route> = get("routes")

    suspend fun directions(routeId: String): List<Direction> = get("directions/${enc(routeId)}")

    suspend fun places(routeId: String, directionId: Int): List<Place> =
        get("stops/${enc(routeId)}/$directionId")

    suspend fun departures(routeId: String, directionId: Int, placeCode: String): NexTripResult =
        get("${enc(routeId)}/$directionId/${enc(placeCode)}")

    suspend fun departures(stopId: Int): NexTripResult = get("$stopId")

    suspend fun departuresFor(favorite: Favorite): NexTripResult {
        val routeId = favorite.routeId
        val directionId = favorite.directionId
        val placeCode = favorite.placeCode
        return when {
            routeId != null && directionId != null && placeCode != null ->
                departures(routeId, directionId, placeCode)
            favorite.stopId != null -> departures(favorite.stopId)
            else -> throw IllegalArgumentException("Favorite has no stop")
        }
    }

    private fun enc(segment: String) = Uri.encode(segment)

    private suspend inline fun <reified T> get(path: String): T = withContext(Dispatchers.IO) {
        val conn = URL("$BASE/$path").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("Accept", "application/json")
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            json.decodeFromString<T>(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }
}
