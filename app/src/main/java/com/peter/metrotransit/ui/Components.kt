package com.peter.metrotransit.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.peter.metrotransit.data.Departure
import com.peter.metrotransit.data.Favorite
import com.peter.metrotransit.data.NexTripApi
import com.peter.metrotransit.data.NexTripResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private const val AUTO_REFRESH_MS = 30_000L

@Composable
fun MetroTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

/** Inner screens sit inside MainActivity's Scaffold, which already handles the bottom insets. */
val NoInsets = WindowInsets(0, 0, 0, 0)

/** One departure: route badge, destination, and time (with a dot when it's a live GPS time). */
@Composable
fun DepartureRow(
    departure: Departure,
    modifier: Modifier = Modifier,
    tracked: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .then(if (tracked) Modifier.background(MaterialTheme.colorScheme.tertiaryContainer) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = MaterialTheme.shapes.small,
        ) {
            Text(
                text = departure.routeShortName,
                modifier = Modifier
                    .widthIn(min = 40.dp)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(departure.description, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (departure.directionText.isNotEmpty()) {
                Text(
                    departure.directionText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = if (departure.actual) "● ${departure.departureText}" else departure.departureText,
            fontWeight = if (departure.actual) FontWeight.Bold else FontWeight.Normal,
            color = if (departure.actual) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Live departures for a favorite, refreshed every 30 s while the screen is resumed. */
class DeparturesLoader(private val favorite: Favorite) {
    var result by mutableStateOf<NexTripResult?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    suspend fun load() {
        try {
            result = NexTripApi.departuresFor(favorite)
            error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "Couldn't load departures"
        }
    }
}

@Composable
fun rememberDeparturesLoader(favorite: Favorite): DeparturesLoader {
    val loader = remember(favorite) { DeparturesLoader(favorite) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(loader, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                loader.load()
                delay(AUTO_REFRESH_MS)
            }
        }
    }
    return loader
}

sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Ok<T>(val value: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

class Loadable<T>(val state: Load<T>, val retry: () -> Unit)

/** Runs [block] once per [key] and exposes the result plus a retry action. */
@Composable
fun <T> rememberLoadable(key: Any?, block: suspend () -> T): Loadable<T> {
    var attempt by remember(key) { mutableIntStateOf(0) }
    val state by produceState<Load<T>>(Load.Loading, key, attempt) {
        value = Load.Loading
        value = try {
            Load.Ok(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Load.Failed("Couldn't reach Metro Transit")
        }
    }
    return Loadable(state) { attempt++ }
}

/** Shows a spinner / error-with-retry, or [content] once loaded. */
@Composable
fun <T> LoadableContent(loadable: Loadable<T>, content: @Composable (T) -> Unit) {
    when (val s = loadable.state) {
        Load.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is Load.Failed -> Column(
            Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(s.message)
            Button(onClick = loadable.retry, modifier = Modifier.padding(top = 12.dp)) { Text("Retry") }
        }
        is Load.Ok -> content(s.value)
    }
}
