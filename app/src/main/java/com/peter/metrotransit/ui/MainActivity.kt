package com.peter.metrotransit.ui

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.peter.metrotransit.data.Favorite
import com.peter.metrotransit.data.FavoritesRepository
import com.peter.metrotransit.data.NexTripApi
import com.peter.metrotransit.tracking.TripTracker

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MetroTheme { AppRoot() }
        }
    }
}

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    SAVED("saved", "Saved", Icons.Default.Favorite),
    BROWSE("browse", "Browse", Icons.Default.Search),
}

private fun NavHostController.switchTab(tab: Tab) = navigate(tab.route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@Composable
private fun AppRoot() {
    val context = LocalContext.current
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val tracked by TripTracker.state.collectAsStateWithLifecycle()

    Scaffold(
        contentWindowInsets = NoInsets,
        bottomBar = {
            Column {
                tracked?.let { TrackingBanner(it, onStop = { TripTracker.stop(context) }) }
                NavigationBar {
                    Tab.entries.forEach { tab ->
                        // Detail screens belong to whichever tab opened them.
                        val selected = backStack?.destination?.hierarchy?.any { it.route == tab.route } == true ||
                            (tab == Tab.SAVED && backStack?.destination?.route == "stop/{id}") ||
                            (tab == Tab.BROWSE && backStack?.destination?.route?.startsWith("view") == true)
                        NavigationBarItem(
                            selected = selected,
                            onClick = { nav.switchTab(tab) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Tab.SAVED.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            composable(Tab.SAVED.route) {
                FavoritesScreen(
                    onAdd = { nav.switchTab(Tab.BROWSE) },
                    onOpen = { id -> nav.navigate("stop/$id") },
                )
            }
            composable(Tab.BROWSE.route) {
                BrowseScreen(onOpen = { stop ->
                    nav.navigate("view?q=" + Uri.encode(NexTripApi.json.encodeToString(Favorite.serializer(), stop)))
                })
            }
            composable("stop/{id}") { entry ->
                SavedStop(entry.arguments?.getString("id").orEmpty(), onBack = { nav.popBackStack() })
            }
            composable("view?q={q}") { entry ->
                val stop = remember(entry) {
                    entry.arguments?.getString("q")?.let {
                        runCatching { NexTripApi.json.decodeFromString(Favorite.serializer(), it) }.getOrNull()
                    }
                }
                if (stop != null) DeparturesScreen(stop, onBack = { nav.popBackStack() })
            }
        }
    }
}

/** Looks up a saved stop by id; keeps showing it if it's unsaved from its own screen. */
@Composable
private fun SavedStop(id: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { FavoritesRepository(context) }
    val favorites by repo.favorites.collectAsStateWithLifecycle(initialValue = null)
    var last by remember { mutableStateOf<Favorite?>(null) }
    favorites?.find { it.id == id }?.let { last = it }
    last?.let { DeparturesScreen(it, onBack = onBack) }
}
