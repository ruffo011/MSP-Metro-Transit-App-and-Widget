package com.peter.metrotransit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.peter.metrotransit.data.Favorite
import com.peter.metrotransit.data.FavoritesRepository
import com.peter.metrotransit.tracking.TripTracker
import kotlinx.coroutines.launch
import java.util.UUID

/** Full departure list for a stop, saved or not. The heart saves or unsaves it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeparturesScreen(stop: Favorite, onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { FavoritesRepository(context) }
    val favorites by repo.favorites.collectAsStateWithLifecycle(initialValue = null)
    val saved = favorites?.find { it.sameStop(stop) }
    val scope = rememberCoroutineScope()

    Scaffold(
        contentWindowInsets = NoInsets,
        topBar = {
            TopAppBar(
                title = { Text(saved?.label ?: stop.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (favorites != null) {
                        IconButton(onClick = {
                            scope.launch {
                                if (saved != null) repo.remove(saved.id)
                                else repo.add(stop.copy(id = UUID.randomUUID().toString()))
                            }
                        }) {
                            Icon(
                                if (saved != null) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (saved != null) "Remove from saved" else "Save stop",
                                tint = if (saved != null) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            DepartureList(stop)
        }
    }
}

@Composable
private fun DepartureList(stop: Favorite) {
    val loader = rememberDeparturesLoader(stop)
    val scope = rememberCoroutineScope()
    val result = loader.result
    val tracked by TripTracker.state.collectAsStateWithLifecycle()
    var trackTarget by remember { mutableStateOf<TrackTarget?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Tap a departure to track it · ● live GPS time",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { scope.launch { loader.load() } }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                }
            }
        }
        loader.error?.let { error ->
            item { Text(error, color = MaterialTheme.colorScheme.error) }
        }
        if (result != null) {
            items(result.alerts) { alert ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                ) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Warning, contentDescription = null)
                        Text(alert.text, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (result.departures.isEmpty()) {
                item {
                    Text(
                        "No upcoming departures",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
            }
            val stopName = result.stops.firstOrNull()?.description ?: stop.label
            items(result.departures) { departure ->
                DepartureRow(
                    departure,
                    tracked = departure.tripId.isNotEmpty() && departure.tripId == tracked?.tripId,
                    onClick = { trackTarget = TrackTarget(departure, stop, stopName) },
                )
                HorizontalDivider()
            }
        } else if (loader.error == null) {
            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
        }
    }

    trackTarget?.let { TrackTripDialog(it, onDismiss = { trackTarget = null }) }
}
