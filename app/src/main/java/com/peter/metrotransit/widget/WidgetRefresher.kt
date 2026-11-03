package com.peter.metrotransit.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.state.getAppWidgetState
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.peter.metrotransit.data.FavoritesRepository
import com.peter.metrotransit.data.NexTripApi
import kotlinx.coroutines.CancellationException

object WidgetRefresher {
    /** Fetches departures for the widget's favorite and re-renders it. */
    suspend fun refresh(context: Context, glanceId: GlanceId) {
        val prefs = getAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId)
        val favoriteId = prefs[WidgetKeys.favoriteId] ?: return
        val favorite = FavoritesRepository(context).get(favoriteId)

        if (favorite == null) {
            updateAppWidgetState(context, glanceId) { it[WidgetKeys.error] = "Saved stop was deleted" }
        } else {
            val encoded: String? = try {
                val departures = NexTripApi.departuresFor(favorite).departures.take(10).map {
                    WidgetDeparture(it.routeShortName, it.description, it.departureTime, it.actual)
                }
                NexTripApi.json.encodeToString(widgetDeparturesSerializer, departures)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            updateAppWidgetState(context, glanceId) { state ->
                state[WidgetKeys.label] = favorite.label
                if (encoded != null) {
                    state[WidgetKeys.departures] = encoded
                    state[WidgetKeys.updatedAt] = System.currentTimeMillis()
                    state.remove(WidgetKeys.error)
                } else {
                    state[WidgetKeys.error] = "Couldn't refresh – tap ↻"
                }
            }
        }
        DeparturesWidget().update(context, glanceId)
    }

    suspend fun refreshAll(context: Context) {
        GlanceAppWidgetManager(context).getGlanceIds(DeparturesWidget::class.java).forEach {
            refresh(context, it)
        }
    }
}

class RefreshAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        WidgetRefresher.refresh(context, glanceId)
    }
}
