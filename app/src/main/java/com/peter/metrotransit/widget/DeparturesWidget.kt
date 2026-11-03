package com.peter.metrotransit.widget

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.peter.metrotransit.data.NexTripApi
import com.peter.metrotransit.ui.MainActivity
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.util.Date

/** Per-widget state, stored in Glance's preferences for each widget instance. */
object WidgetKeys {
    val favoriteId = stringPreferencesKey("favorite_id")
    val label = stringPreferencesKey("label")
    val departures = stringPreferencesKey("departures")
    val updatedAt = longPreferencesKey("updated_at")
    val error = stringPreferencesKey("error")
}

@Serializable
data class WidgetDeparture(val route: String, val destination: String, val time: Long, val live: Boolean)

val widgetDeparturesSerializer = ListSerializer(WidgetDeparture.serializer())

private const val MAX_ROWS = 5

class DeparturesWidget : GlanceAppWidget() {
    override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            GlanceTheme {
                WidgetContent(currentState())
            }
        }
    }
}

@Composable
private fun WidgetContent(prefs: Preferences) {
    val context = LocalContext.current
    val timeFormat = DateFormat.getTimeFormat(context)
    val primary = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp)
    val secondary = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp)

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(16.dp)
            .padding(12.dp),
    ) {
        if (prefs[WidgetKeys.favoriteId] == null) {
            Text(
                "Long-press → reconfigure to choose a stop",
                style = primary,
                modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>()),
            )
        } else {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    prefs[WidgetKeys.label].orEmpty(),
                    style = primary.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity<MainActivity>()),
                )
                Text(
                    "↻",
                    style = primary.copy(fontSize = 18.sp, color = GlanceTheme.colors.primary),
                    modifier = GlanceModifier.padding(start = 8.dp).clickable(actionRunCallback<RefreshAction>()),
                )
            }
            Spacer(GlanceModifier.padding(top = 4.dp))

            val now = System.currentTimeMillis() / 1000
            val departures = prefs[WidgetKeys.departures]
                ?.let { runCatching { NexTripApi.json.decodeFromString(widgetDeparturesSerializer, it) }.getOrNull() }
                .orEmpty()
                .filter { it.time >= now - 60 }
                .take(MAX_ROWS)

            if (departures.isEmpty()) {
                Text(
                    if (prefs[WidgetKeys.updatedAt] == null) "Loading…" else "No upcoming departures",
                    style = secondary,
                )
            }
            departures.forEach { d ->
                Row(
                    modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        d.route,
                        style = primary.copy(fontWeight = FontWeight.Bold, color = GlanceTheme.colors.primary),
                        maxLines = 1,
                        modifier = GlanceModifier.width(40.dp),
                    )
                    Text(d.destination, style = primary, maxLines = 1, modifier = GlanceModifier.defaultWeight())
                    Text(
                        (if (d.live) "● " else "") + timeFormat.format(Date(d.time * 1000)),
                        style = if (d.live) primary.copy(fontWeight = FontWeight.Bold) else primary,
                        modifier = GlanceModifier.padding(start = 6.dp),
                    )
                }
            }

            Spacer(GlanceModifier.defaultWeight())
            val error = prefs[WidgetKeys.error]
            val updatedAt = prefs[WidgetKeys.updatedAt]
            Text(
                when {
                    error != null -> error
                    updatedAt != null -> "Updated " + timeFormat.format(Date(updatedAt))
                    else -> ""
                },
                style = secondary,
            )
        }
    }
}
