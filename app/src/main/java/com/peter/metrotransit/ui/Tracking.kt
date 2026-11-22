package com.peter.metrotransit.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.peter.metrotransit.data.Departure
import com.peter.metrotransit.data.Favorite
import com.peter.metrotransit.tracking.AlertMode
import com.peter.metrotransit.tracking.ChipMode
import com.peter.metrotransit.tracking.TrackedTrip
import com.peter.metrotransit.tracking.TrackingSettings
import com.peter.metrotransit.tracking.TripTracker
import com.peter.metrotransit.tracking.statusLine

/** A departure the user tapped, with the stop it was shown for. */
data class TrackTarget(val departure: Departure, val stop: Favorite, val stopName: String)

@Composable
fun TrackTripDialog(target: TrackTarget, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { TrackingSettings(context) }
    val savedMode by settings.alertMode.collectAsState(initial = null)
    var chosen by remember { mutableStateOf<AlertMode?>(null) }
    val mode = chosen ?: savedMode ?: AlertMode.ONE_MIN
    val savedChip by settings.chipMode.collectAsState(initial = null)
    var chosenChip by remember { mutableStateOf<ChipMode?>(null) }
    val chip = chosenChip ?: savedChip ?: ChipMode.COUNTDOWN
    val d = target.departure

    val start = {
        // The service saves both choices; this dialog's scope ends as soon as it closes.
        TripTracker.start(context, d, target.stop, target.stopName, mode, chip)
        onDismiss()
    }
    // Tracking still runs without permission, but the notifications would be hidden.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Notifications, contentDescription = null) },
        title = { Text("Track ${d.routeShortName} to ${d.description}?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("${d.departureText} at ${target.stopName}")
                Text(
                    "Alert me when the time changes by:",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                )
                AlertMode.entries.forEach { option ->
                    RadioRow(option.label, selected = option == mode) { chosen = option }
                }
                Text(
                    "Status bar chip shows:",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                )
                ChipMode.entries.forEach { option ->
                    RadioRow(option.label, selected = option == chip) { chosenChip = option }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = d.tripId.isNotEmpty(),
                onClick = {
                    val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
                    if (needsPermission) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else start()
                },
            ) { Text("Start tracking") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp))
    }
}

/** Shown above the tab bar while a trip is being tracked. */
@Composable
fun TrackingBanner(trip: TrackedTrip, onStop: () -> Unit) {
    val context = LocalContext.current
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Icon(
                Icons.Default.Notifications,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    "${trip.route} → ${trip.destination} · ${trip.stopName}",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                    trip.statusLine(DateFormat.getTimeFormat(context)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            TextButton(onClick = onStop) { Text("Stop") }
        }
    }
}
