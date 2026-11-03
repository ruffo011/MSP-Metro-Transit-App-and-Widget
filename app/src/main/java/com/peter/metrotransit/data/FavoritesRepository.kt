package com.peter.metrotransit.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer

private val Context.favoritesStore by preferencesDataStore("favorites")

class FavoritesRepository(context: Context) {
    private val store = context.applicationContext.favoritesStore
    private val key = stringPreferencesKey("favorites")
    private val serializer = ListSerializer(Favorite.serializer())

    val favorites: Flow<List<Favorite>> = store.data.map { decode(it[key]) }

    suspend fun get(id: String): Favorite? = favorites.first().find { it.id == id }

    suspend fun add(favorite: Favorite) = update { it + favorite }

    suspend fun remove(id: String) = update { list -> list.filterNot { it.id == id } }

    suspend fun rename(id: String, label: String) = update { list ->
        list.map { if (it.id == id) it.copy(label = label) else it }
    }

    private suspend fun update(transform: (List<Favorite>) -> List<Favorite>) {
        store.edit { prefs ->
            prefs[key] = NexTripApi.json.encodeToString(serializer, transform(decode(prefs[key])))
        }
    }

    private fun decode(raw: String?): List<Favorite> =
        if (raw.isNullOrEmpty()) emptyList()
        else runCatching { NexTripApi.json.decodeFromString(serializer, raw) }.getOrDefault(emptyList())
}
