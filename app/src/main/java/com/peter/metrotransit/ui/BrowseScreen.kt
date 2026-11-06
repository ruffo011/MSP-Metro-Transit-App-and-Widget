package com.peter.metrotransit.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.peter.metrotransit.data.Direction
import com.peter.metrotransit.data.Favorite
import com.peter.metrotransit.data.NexTripApi
import com.peter.metrotransit.data.Route
import com.peter.metrotransit.data.ScheduleApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer

/** Keeps a picked route/direction across navigation, since remember{} state is dropped. */
private fun <T : Any> jsonSaver(serializer: KSerializer<T>) = Saver<T?, String>(
    save = { value -> value?.let { NexTripApi.json.encodeToString(serializer, it) } },
    restore = { NexTripApi.json.decodeFromString(serializer, it) },
)

/** Pick route → direction → stop, or type a stop number, and open its departures without saving. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(onOpen: (Favorite) -> Unit) {
    var route by rememberSaveable(stateSaver = jsonSaver(Route.serializer())) { mutableStateOf<Route?>(null) }
    var direction by rememberSaveable(stateSaver = jsonSaver(Direction.serializer())) {
        mutableStateOf<Direction?>(null)
    }

    val goBack: () -> Unit = {
        when {
            direction != null -> direction = null
            route != null -> route = null
        }
    }
    BackHandler(enabled = route != null, onBack = goBack)

    Scaffold(
        contentWindowInsets = NoInsets,
        topBar = {
            TopAppBar(
                title = {
                    val r = route
                    val d = direction
                    Text(
                        when {
                            r == null -> "Browse"
                            d == null -> shortName(r)
                            else -> "${shortName(r)} · ${d.name}"
                        },
                    )
                },
                navigationIcon = {
                    if (route != null) {
                        IconButton(onClick = goBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            val r = route
            val d = direction
            when {
                r == null -> RoutePicker(
                    onRoute = { route = it },
                    onStopNumber = { stopId ->
                        val result = NexTripApi.departures(stopId)
                        val name = result.stops.firstOrNull()?.description ?: "Stop"
                        onOpen(Favorite(id = "", label = "$name (#$stopId)", stopId = stopId))
                    },
                )
                d == null -> DirectionPicker(r, onDirection = { direction = it })
                else -> StopPicker(r, d, onStop = onOpen)
            }
        }
    }
}

private fun shortName(route: Route) = route.label.removePrefix("METRO ")

@Composable
private fun RoutePicker(onRoute: (Route) -> Unit, onStopNumber: suspend (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var stopText by rememberSaveable { mutableStateOf("") }
    var stopError by remember { mutableStateOf<String?>(null) }
    var looking by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = stopText,
            onValueChange = { v -> stopText = v.filter { it.isDigit() }.take(6); stopError = null },
            label = { Text("Stop number") },
            isError = stopError != null,
            supportingText = stopError?.let { { Text(it) } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
        )
        Button(
            enabled = stopText.isNotEmpty() && !looking,
            onClick = {
                scope.launch {
                    looking = true
                    try {
                        onStopNumber(stopText.toInt())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        stopError = "Stop not found"
                    } finally {
                        looking = false
                    }
                }
            },
        ) { Text("Go") }
    }
    HorizontalDivider()
    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = { Text("Search lines (e.g. Blue, 21, A Line)") },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
    )

    val routes = rememberLoadable(Unit) { NexTripApi.routes() }
    LoadableContent(routes) { all ->
        val shown = all.filter {
            query.isBlank() || it.label.contains(query.trim(), ignoreCase = true) || it.routeId == query.trim()
        }
        PickerList(shown, label = { it.label }, onClick = onRoute)
    }
}

@Composable
private fun DirectionPicker(route: Route, onDirection: (Direction) -> Unit) {
    val directions = rememberLoadable(route.routeId) { NexTripApi.directions(route.routeId) }
    LoadableContent(directions) { PickerList(it, label = { d -> d.name }, onClick = onDirection) }
}

private class StopChoice(val name: String, val stop: Favorite)

/** Every stop from the Schedule API, or NexTrip's timepoint stops if that fails. */
@Composable
private fun StopPicker(route: Route, direction: Direction, onStop: (Favorite) -> Unit) {
    val prefix = "${shortName(route)} ${direction.name} · "
    val stops = rememberLoadable(route.routeId to direction.id) {
        try {
            ScheduleApi.stops(route.routeId, direction.id).map { s ->
                StopChoice(
                    s.name,
                    Favorite(
                        id = "",
                        label = prefix + s.name,
                        routeId = route.routeId,
                        directionId = direction.id,
                        stopId = s.stopId,
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            NexTripApi.places(route.routeId, direction.id).map { p ->
                StopChoice(
                    p.description,
                    Favorite(
                        id = "",
                        label = prefix + p.description,
                        routeId = route.routeId,
                        directionId = direction.id,
                        placeCode = p.code,
                    ),
                )
            }
        }
    }
    LoadableContent(stops) { PickerList(it, label = { s -> s.name }, onClick = { s -> onStop(s.stop) }) }
}

@Composable
private fun <T> PickerList(items: List<T>, label: (T) -> String, onClick: (T) -> Unit) {
    if (items.isEmpty()) {
        Text(
            "Nothing found",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp),
        )
        return
    }
    LazyColumn(Modifier.fillMaxSize()) {
        items(items) { item ->
            ListItem(
                headlineContent = { Text(label(item)) },
                modifier = Modifier.clickable { onClick(item) },
            )
            HorizontalDivider()
        }
    }
}
