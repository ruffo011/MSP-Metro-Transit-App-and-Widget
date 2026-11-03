package com.peter.metrotransit.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.peter.metrotransit.data.Favorite
import com.peter.metrotransit.data.FavoritesRepository
import com.peter.metrotransit.ui.MainActivity
import com.peter.metrotransit.ui.MetroTheme
import kotlinx.coroutines.launch

/** Shown when a widget is placed (or reconfigured): pick which favorite it displays. */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        val resultIntent = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_CANCELED, resultIntent)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        enableEdgeToEdge()
        setContent {
            MetroTheme {
                ConfigScreen(
                    onPick = { favorite ->
                        lifecycleScope.launch {
                            val glanceId = GlanceAppWidgetManager(this@WidgetConfigActivity).getGlanceIdBy(appWidgetId)
                            updateAppWidgetState(this@WidgetConfigActivity, glanceId) { state ->
                                state[WidgetKeys.favoriteId] = favorite.id
                                state[WidgetKeys.label] = favorite.label
                                state.remove(WidgetKeys.departures)
                                state.remove(WidgetKeys.updatedAt)
                                state.remove(WidgetKeys.error)
                            }
                            RefreshWorker.schedule(this@WidgetConfigActivity)
                            WidgetRefresher.refresh(this@WidgetConfigActivity, glanceId)
                            setResult(RESULT_OK, resultIntent)
                            finish()
                        }
                    },
                    onOpenApp = { startActivity(Intent(this, MainActivity::class.java)) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConfigScreen(onPick: (Favorite) -> Unit, onOpenApp: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { FavoritesRepository(context) }
    val favorites by repo.favorites.collectAsStateWithLifecycle(initialValue = null)

    Scaffold(topBar = { TopAppBar(title = { Text("Choose a stop for this widget") }) }) { padding ->
        val list = favorites ?: return@Scaffold
        if (list.isEmpty()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("You haven't saved any stops yet.")
                Button(onClick = onOpenApp, modifier = Modifier.padding(top = 16.dp)) { Text("Open app to add one") }
            }
            return@Scaffold
        }
        LazyColumn(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            items(list, key = { it.id }) { favorite ->
                ListItem(
                    headlineContent = { Text(favorite.label) },
                    modifier = Modifier.clickable { onPick(favorite) },
                )
                HorizontalDivider()
            }
        }
    }
}
