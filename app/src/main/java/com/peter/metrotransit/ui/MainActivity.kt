package com.peter.metrotransit.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MetroTheme {
                val nav = rememberNavController()
                NavHost(navController = nav, startDestination = "favorites") {
                    composable("favorites") {
                        FavoritesScreen(
                            onAdd = { nav.navigate("add") },
                            onOpen = { id -> nav.navigate("departures/$id") },
                        )
                    }
                    composable("add") {
                        AddFavoriteScreen(onDone = { nav.popBackStack() })
                    }
                    composable("departures/{id}") { entry ->
                        DeparturesScreen(
                            favoriteId = entry.arguments?.getString("id").orEmpty(),
                            onBack = { nav.popBackStack() },
                        )
                    }
                }
            }
        }
    }
}
