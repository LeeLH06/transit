package my.transit.kltracker.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import my.transit.kltracker.data.model.FavoriteRoute
import my.transit.kltracker.data.model.FavoriteStop
import org.json.JSONArray
import org.json.JSONObject

private val Context.favoritesDataStore by preferencesDataStore(name = "kl_transit_favorites")

class FavoritesStore(private val context: Context) {

    private val routesKey = stringPreferencesKey("favorite_routes_json")
    private val stopsKey = stringPreferencesKey("favorite_stops_json")

    val favoriteRoutes: Flow<List<FavoriteRoute>> = context.favoritesDataStore.data.map { prefs ->
        decodeRoutes(prefs[routesKey])
    }

    val favoriteStops: Flow<List<FavoriteStop>> = context.favoritesDataStore.data.map { prefs ->
        decodeStops(prefs[stopsKey])
    }

    suspend fun toggleRoute(route: FavoriteRoute) {
        context.favoritesDataStore.edit { prefs ->
            val current = decodeRoutes(prefs[routesKey]).toMutableList()
            val existingIdx = current.indexOfFirst { it.routeKey == route.routeKey }
            if (existingIdx >= 0) {
                current.removeAt(existingIdx)
            } else {
                current.add(0, route)
            }
            prefs[routesKey] = encodeRoutes(current)
        }
    }

    suspend fun toggleStop(stop: FavoriteStop) {
        context.favoritesDataStore.edit { prefs ->
            val current = decodeStops(prefs[stopsKey]).toMutableList()
            val existingIdx = current.indexOfFirst { it.stopKey == stop.stopKey }
            if (existingIdx >= 0) {
                current.removeAt(existingIdx)
            } else {
                current.add(0, stop)
            }
            prefs[stopsKey] = encodeStops(current)
        }
    }

    private fun encodeRoutes(items: List<FavoriteRoute>): String {
        val arr = JSONArray()
        items.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("routeKey", r.routeKey)
                    put("sourceId", r.sourceId)
                    put("routeId", r.routeId)
                    put("displayTitle", r.displayTitle)
                    put("longName", r.longName)
                    put("modeName", r.modeName)
                    put("colorHex", r.colorHex)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeRoutes(json: String?): List<FavoriteRoute> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                FavoriteRoute(
                    routeKey = obj.getString("routeKey"),
                    sourceId = obj.getString("sourceId"),
                    routeId = obj.getString("routeId"),
                    displayTitle = obj.optString("displayTitle"),
                    longName = obj.optString("longName"),
                    modeName = obj.optString("modeName"),
                    colorHex = obj.optLong("colorHex", 0xFF0077B6L)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeStops(items: List<FavoriteStop>): String {
        val arr = JSONArray()
        items.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("stopKey", s.stopKey)
                    put("sourceId", s.sourceId)
                    put("stopId", s.stopId)
                    put("name", s.name)
                    put("code", s.code)
                    put("lat", s.lat)
                    put("lon", s.lon)
                    put("modeName", s.modeName)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeStops(json: String?): List<FavoriteStop> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            List(arr.length()) { i ->
                val obj = arr.getJSONObject(i)
                FavoriteStop(
                    stopKey = obj.getString("stopKey"),
                    sourceId = obj.getString("sourceId"),
                    stopId = obj.getString("stopId"),
                    name = obj.optString("name"),
                    code = obj.optString("code"),
                    lat = obj.optDouble("lat", 0.0),
                    lon = obj.optDouble("lon", 0.0),
                    modeName = obj.optString("modeName")
                )
            }
        }.getOrDefault(emptyList())
    }
}
