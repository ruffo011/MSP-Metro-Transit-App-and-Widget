package com.peter.metrotransit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.peter.metrotransit.data.Departure
import com.peter.metrotransit.data.Favorite
import com.peter.metrotransit.data.FavoritesRepository
import com.peter.metrotransit.tracking.TripTracker
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

private const val PREVIEW_COUNT = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(onAdd: () -> Unit, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val repo = remember { FavoritesRepository(context) }
    val favorites by repo.favorites.collectAsStateWithLifecycle(initialValue = null)
    val tracked by TripTracker.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Favorite?>(null) }
    var trackTarget by remember { mutableStateOf<TrackTarget?>(null) }

    Scaffold(
        contentWindowInsets = NoInsets,
        topBar = { TopAppBar(title = { Text("Saved stops") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAdd) { Icon(Icons.Default.Add, contentDescription = "Add stop") }
        },
    ) { padding ->
        val list = favorites ?: return@Scaffold
        if (list.isEmpty()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "No saved stops yet.\nFind one in Browse, then tap ♡ to save it.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }

        val loaders = list.map { fav -> key(fav.id) { fav to rememberDeparturesLoader(fav) } }
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = {
                scope.launch {
                    refreshing = true
                    loaders.map { (_, loader) -> async { loader.load() } }.awaitAll()
                    refreshing = false
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            LazyColumn(
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(loaders, key = { it.first.id }) { (fav, loader) ->
                    FavoriteCard(
                        favorite = fav,
                        loader = loader,
                        trackedTripId = tracked?.tripId,
                        onTrack = { departure, stopName -> trackTarget = TrackTarget(departure, fav, stopName) },
                        onOpen = { onOpen(fav.id) },
                        onRename = { renaming = fav },
                        onDelete = { scope.launch { repo.remove(fav.id) } },
                    )
                }
            }
        }
    }

    trackTarget?.let { TrackTripDialog(it, onDismiss = { trackTarget = null }) }

    renaming?.let { fav ->
        var text by remember(fav.id) { mutableStateOf(fav.label) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename") },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
            confirmButton = {
                TextButton(
                    enabled = text.isNotBlank(),
                    onClick = {
                        scope.launch { repo.rename(fav.id, text.trim()) }
                        renaming = null
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun FavoriteCard(
    favorite: Favorite,
    loader: DeparturesLoader,
    trackedTripId: String?,
    onTrack: (Departure, String) -> Unit,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    favorite.label,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Rename") }, onClick = { menuOpen = false; onRename() })
                        DropdownMenuItem(text = { Text("Delete") }, onClick = { menuOpen = false; onDelete() })
                    }
                }
            }
            Column(Modifier.padding(end = 12.dp)) {
                val result = loader.result
                val error = loader.error
                when {
                    error != null && result == null -> Text(error, color = MaterialTheme.colorScheme.error)
                    result == null -> Text("Loading…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    result.departures.isEmpty() ->
                        Text("No upcoming departures", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    else -> {
                        val stopName = result.stops.firstOrNull()?.description ?: favorite.label
                        result.departures.take(PREVIEW_COUNT).forEach { d ->
                            DepartureRow(
                                d,
                                tracked = d.tripId.isNotEmpty() && d.tripId == trackedTripId,
                                onClick = { onTrack(d, stopName) },
                            )
                        }
                    }
                }
            }
        }
    }
}
