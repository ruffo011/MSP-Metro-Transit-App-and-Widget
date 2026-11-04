package com.peter.metrotransit.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Route(
    @SerialName("route_id") val routeId: String,
    @SerialName("route_label") val label: String,
)

@Serializable
data class Direction(
    @SerialName("direction_id") val id: Int,
    @SerialName("direction_name") val name: String,
)

@Serializable
data class Place(
    @SerialName("place_code") val code: String,
    val description: String,
)

@Serializable
data class NexTripResult(
    val stops: List<StopInfo> = emptyList(),
    val alerts: List<Alert> = emptyList(),
    val departures: List<Departure> = emptyList(),
)

@Serializable
data class StopInfo(
    @SerialName("stop_id") val stopId: Int,
    val description: String = "",
)

@Serializable
data class Alert(
    @SerialName("stop_closed") val stopClosed: Boolean = false,
    @SerialName("alert_text") val text: String = "",
)

@Serializable
data class Departure(
    /** True when the time comes from live vehicle tracking, false when it's the schedule. */
    val actual: Boolean = false,
    @SerialName("trip_id") val tripId: String = "",
    @SerialName("departure_text") val departureText: String = "",
    /** Unix epoch seconds. */
    @SerialName("departure_time") val departureTime: Long = 0,
    val description: String = "",
    @SerialName("route_short_name") val routeShortName: String = "",
    @SerialName("direction_text") val directionText: String = "",
)

/**
 * A saved stop. Either a single line at a stop (route + direction + place code)
 * or every line serving a stop number (stopId only).
 */
@Serializable
data class Favorite(
    val id: String,
    val label: String,
    val routeId: String? = null,
    val directionId: Int? = null,
    val placeCode: String? = null,
    val stopId: Int? = null,
) {
    fun sameStop(other: Favorite) = routeId == other.routeId && directionId == other.directionId &&
        placeCode == other.placeCode && stopId == other.stopId
}
