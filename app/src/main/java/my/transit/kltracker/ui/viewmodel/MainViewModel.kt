package my.transit.kltracker.ui.viewmodel

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.location.Location
import android.location.LocationManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import my.transit.kltracker.data.local.FavoritesStore
import my.transit.kltracker.data.model.ArrivalEstimate
import my.transit.kltracker.data.model.FavoriteRoute
import my.transit.kltracker.data.model.FavoriteStop
import my.transit.kltracker.data.model.FeedSource
import my.transit.kltracker.data.model.FeedStatus
import my.transit.kltracker.data.model.LatLngPoint
import my.transit.kltracker.data.model.NearbyStopItem
import my.transit.kltracker.data.model.StaticFeedData
import my.transit.kltracker.data.model.TransitMode
import my.transit.kltracker.data.model.TransitRoute
import my.transit.kltracker.data.model.TransitStop
import my.transit.kltracker.data.model.VehicleMarker
import my.transit.kltracker.data.repository.TransitRepository
import my.transit.kltracker.data.util.TransitUtils

data class MapFocusTarget(
    val lat: Double,
    val lon: Double,
    val zoom: Double,
    val token: Long = System.nanoTime()
)

data class TransitUiState(
    val isInitialLoading: Boolean = true,
    val isRefreshingLive: Boolean = false,
    val feedStatuses: Map<FeedSource, FeedStatus> = FeedSource.entries.associateWith {
        FeedStatus(source = it, isLoading = true, isScheduledOnly = it.realtimeUrl == null)
    },
    val liveVehicles: List<VehicleMarker> = emptyList(),
    val scheduledRailVehicles: List<VehicleMarker> = emptyList(),
    val selectedModes: Set<TransitMode> = TransitMode.entries.toSet(),
    val selectedRouteKey: String? = null,
    val selectedRoute: TransitRoute? = null,
    val selectedRoutePolylines: List<List<LatLngPoint>> = emptyList(),
    val selectedVehicle: VehicleMarker? = null,
    val selectedStop: TransitStop? = null,
    val selectedStopArrivals: List<ArrivalEstimate> = emptyList(),
    val selectedStopRoutes: List<TransitRoute> = emptyList(),
    val showRouteLines: Boolean = true,
    val showStops: Boolean = true,
    val showScheduledRail: Boolean = true,
    val userLocation: LatLngPoint? = null,
    val hasLocationPermission: Boolean = false,
    val searchQuery: String = "",
    val lastLiveSyncMillis: Long = 0L,
    val mapFocusTarget: MapFocusTarget? = null,
    val allRoutes: List<TransitRoute> = emptyList(),
    val allStops: List<TransitStop> = emptyList()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = TransitRepository(application)
    private val favoritesStore = FavoritesStore(application)

    private val staticFeeds = HashMap<FeedSource, StaticFeedData>()

    private val _uiState = MutableStateFlow(TransitUiState())
    val uiState: StateFlow<TransitUiState> = _uiState.asStateFlow()

    val favoriteRoutes: StateFlow<List<FavoriteRoute>> = favoritesStore.favoriteRoutes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteStops: StateFlow<List<FavoriteStop>> = favoritesStore.favoriteStops
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val visibleVehicles: StateFlow<List<VehicleMarker>> = _uiState
        .map { s ->
            val combined = if (s.showScheduledRail) {
                s.liveVehicles + s.scheduledRailVehicles
            } else {
                s.liveVehicles
            }
            combined.filter { v ->
                if (s.selectedRouteKey != null) {
                    v.routeKey == s.selectedRouteKey
                } else {
                    s.selectedModes.contains(v.mode)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var pollingJob: Job? = null
    private var railTimerJob: Job? = null
    private var isAppInForeground = true

    init {
        viewModelScope.launch {
            loadAllStaticFeeds(forceRefresh = false)
            refreshLiveVehicles()
            startLoopsIfNeeded()
        }
    }

    fun onForegroundChanged(inForeground: Boolean) {
        isAppInForeground = inForeground
        if (inForeground) {
            startLoopsIfNeeded()
            refreshScheduledRail()
        } else {
            pollingJob?.cancel()
            railTimerJob?.cancel()
            pollingJob = null
            railTimerJob = null
        }
    }

    private fun startLoopsIfNeeded() {
        if (!isAppInForeground) return
        if (pollingJob?.isActive != true) {
            pollingJob = viewModelScope.launch {
                while (isActive) {
                    delay(20_000L)
                    refreshLiveVehicles()
                }
            }
        }
        if (railTimerJob?.isActive != true) {
            railTimerJob = viewModelScope.launch {
                while (isActive) {
                    delay(5_000L)
                    refreshScheduledRail()
                }
            }
        }
    }

    fun reloadAll(forceStaticRefresh: Boolean = false) {
        viewModelScope.launch {
            if (forceStaticRefresh) {
                loadAllStaticFeeds(forceRefresh = true)
            }
            refreshLiveVehicles()
            refreshScheduledRail()
        }
    }

    private suspend fun loadAllStaticFeeds(forceRefresh: Boolean) = coroutineScope {
        _uiState.update { state ->
            val loadingStatuses = state.feedStatuses.mapValues { (source, st) ->
                st.copy(isLoading = true, isScheduledOnly = source.realtimeUrl == null)
            }
            state.copy(isInitialLoading = staticFeeds.isEmpty(), feedStatuses = loadingStatuses)
        }

        val deferreds = FeedSource.entries.map { source ->
            async {
                source to repository.loadStaticFeed(source, forceRefresh = forceRefresh)
            }
        }
        val results = deferreds.awaitAll()

        val updatedStatuses = _uiState.value.feedStatuses.toMutableMap()
        results.forEach { (source, result) ->
            result.onSuccess { data ->
                staticFeeds[source] = data
                val existing = updatedStatuses[source] ?: FeedStatus(source)
                updatedStatuses[source] = existing.copy(
                    isLoading = false,
                    isScheduledOnly = source.realtimeUrl == null,
                    errorMessage = if (source == FeedSource.RAPID_RAIL_KL) null else existing.errorMessage
                )
            }.onFailure { err ->
                val existing = updatedStatuses[source] ?: FeedStatus(source)
                updatedStatuses[source] = existing.copy(
                    isLoading = false,
                    errorMessage = err.message ?: "Failed to load static schedule"
                )
            }
        }

        val allRoutes = staticFeeds.values
            .flatMap { it.routes.values }
            .sortedWith(compareBy<TransitRoute> { it.mode.ordinal }.thenBy { it.displayTitle })
        val allStops = staticFeeds.values
            .flatMap { it.stops.values }
            .sortedBy { it.name }

        _uiState.update { state ->
            state.copy(
                isInitialLoading = false,
                feedStatuses = updatedStatuses,
                allRoutes = allRoutes,
                allStops = allStops
            )
        }
        refreshScheduledRail()
    }

    fun refreshLiveVehicles() {
        viewModelScope.launch {
            if (_uiState.value.isRefreshingLive) return@launch
            _uiState.update { it.copy(isRefreshingLive = true) }

            val liveSources = FeedSource.entries.filter { it.realtimeUrl != null }
            val results = coroutineScope {
                liveSources.map { source ->
                    async {
                        source to repository.fetchLiveVehicles(source, staticFeeds[source])
                    }
                }.awaitAll()
            }

            val statuses = _uiState.value.feedStatuses.toMutableMap()
            val bySource = _uiState.value.liveVehicles.groupBy { it.source }.toMutableMap()
            val now = System.currentTimeMillis()
            var anySuccess = false

            results.forEach { (source, result) ->
                result.onSuccess { markers ->
                    anySuccess = true
                    bySource[source] = markers
                    statuses[source] = FeedStatus(
                        source = source,
                        count = markers.size,
                        lastUpdatedMillis = now,
                        isLoading = false,
                        isScheduledOnly = false,
                        errorMessage = null
                    )
                }.onFailure { err ->
                    val previous = statuses[source] ?: FeedStatus(source)
                    statuses[source] = previous.copy(
                        isLoading = false,
                        errorMessage = err.message ?: "Feed unavailable"
                    )
                }
            }

            val mergedLive = bySource.values.flatten()
            _uiState.update { state ->
                val updatedSelectedVehicle = state.selectedVehicle?.let { sel ->
                    if (!sel.isScheduledEstimate) mergedLive.firstOrNull { it.id == sel.id } ?: sel else sel
                }
                val updatedArrivals = state.selectedStop?.let { stop ->
                    repository.computeStopArrivals(stop, staticFeeds[stop.source], mergedLive)
                } ?: state.selectedStopArrivals

                state.copy(
                    isRefreshingLive = false,
                    feedStatuses = statuses,
                    liveVehicles = mergedLive,
                    selectedVehicle = updatedSelectedVehicle,
                    selectedStopArrivals = updatedArrivals,
                    lastLiveSyncMillis = if (anySuccess) now else state.lastLiveSyncMillis
                )
            }
        }
    }

    private fun refreshScheduledRail() {
        val railStatic = staticFeeds[FeedSource.RAPID_RAIL_KL] ?: return
        val scheduled = repository.computeScheduledRailPositions(railStatic)
        val statuses = _uiState.value.feedStatuses.toMutableMap()
        statuses[FeedSource.RAPID_RAIL_KL] = FeedStatus(
            source = FeedSource.RAPID_RAIL_KL,
            count = scheduled.size,
            lastUpdatedMillis = System.currentTimeMillis(),
            isLoading = false,
            isScheduledOnly = true,
            errorMessage = null
        )

        _uiState.update { state ->
            val updatedArrivals = state.selectedStop?.takeIf { it.source == FeedSource.RAPID_RAIL_KL }?.let { stop ->
                repository.computeStopArrivals(stop, railStatic, state.liveVehicles)
            } ?: state.selectedStopArrivals

            state.copy(
                scheduledRailVehicles = scheduled,
                feedStatuses = statuses,
                selectedStopArrivals = updatedArrivals
            )
        }
    }

    fun toggleMode(mode: TransitMode) {
        _uiState.update { state ->
            val current = state.selectedModes
            val next = if (current.size == TransitMode.entries.size) {
                setOf(mode)
            } else if (current.contains(mode)) {
                val removed = current - mode
                if (removed.isEmpty()) TransitMode.entries.toSet() else removed
            } else {
                current + mode
            }
            state.copy(selectedModes = next, selectedRouteKey = null, selectedRoute = null, selectedRoutePolylines = emptyList())
        }
    }

    fun selectAllModes() {
        _uiState.update {
            it.copy(
                selectedModes = TransitMode.entries.toSet(),
                selectedRouteKey = null,
                selectedRoute = null,
                selectedRoutePolylines = emptyList()
            )
        }
    }

    fun toggleShowRouteLines() {
        _uiState.update { it.copy(showRouteLines = !it.showRouteLines) }
    }

    fun toggleShowStops() {
        _uiState.update { it.copy(showStops = !it.showStops) }
    }

    fun toggleShowScheduledRail() {
        _uiState.update { it.copy(showScheduledRail = !it.showScheduledRail) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectVehicle(vehicle: VehicleMarker?) {
        if (vehicle == null) {
            _uiState.update { it.copy(selectedVehicle = null) }
            return
        }
        val staticData = staticFeeds[vehicle.source]
        val route = staticData?.routes?.get(vehicle.routeId)
        val polylines = repository.getRoutePolylines(staticData, vehicle.routeId)
        _uiState.update {
            it.copy(
                selectedVehicle = vehicle,
                selectedStop = null,
                selectedRouteKey = vehicle.routeKey,
                selectedRoute = route,
                selectedRoutePolylines = polylines
            )
        }
    }

    fun selectRoute(route: TransitRoute, focusMap: Boolean = false) {
        val staticData = staticFeeds[route.source]
        val polylines = repository.getRoutePolylines(staticData, route.routeId)
        val focus = if (focusMap) {
            val firstPoint = polylines.firstOrNull()?.let { it[it.size / 2] }
                ?: (_uiState.value.liveVehicles + _uiState.value.scheduledRailVehicles)
                    .firstOrNull { it.routeKey == route.key }
                    ?.let { LatLngPoint(it.lat, it.lon) }
            firstPoint?.let { MapFocusTarget(it.lat, it.lon, 12.6) }
        } else {
            null
        }
        _uiState.update {
            it.copy(
                selectedRouteKey = route.key,
                selectedRoute = route,
                selectedRoutePolylines = polylines,
                selectedVehicle = null,
                selectedStop = null,
                mapFocusTarget = focus ?: it.mapFocusTarget
            )
        }
    }

    fun clearSelectedRoute() {
        _uiState.update {
            it.copy(
                selectedRouteKey = null,
                selectedRoute = null,
                selectedRoutePolylines = emptyList()
            )
        }
    }

    fun selectStop(stop: TransitStop?, focusMap: Boolean = false) {
        if (stop == null) {
            _uiState.update { it.copy(selectedStop = null, selectedStopArrivals = emptyList(), selectedStopRoutes = emptyList()) }
            return
        }
        val staticData = staticFeeds[stop.source]
        val arrivals = repository.computeStopArrivals(stop, staticData, _uiState.value.liveVehicles)
        val routes = repository.getRoutesForStop(staticData, stop.stopId)
        _uiState.update {
            it.copy(
                selectedStop = stop,
                selectedStopArrivals = arrivals,
                selectedStopRoutes = routes,
                selectedVehicle = null,
                mapFocusTarget = if (focusMap) MapFocusTarget(stop.lat, stop.lon, 15.2) else it.mapFocusTarget
            )
        }
    }

    fun focusOnFavoriteRoute(fav: FavoriteRoute) {
        val source = FeedSource.fromId(fav.sourceId) ?: return
        val route = staticFeeds[source]?.routes?.get(fav.routeId)
        if (route != null) {
            selectRoute(route, focusMap = true)
        }
    }

    fun focusOnFavoriteStop(fav: FavoriteStop) {
        val source = FeedSource.fromId(fav.sourceId) ?: return
        val stop = staticFeeds[source]?.stops?.get(fav.stopId)
            ?: TransitStop(
                key = fav.stopKey,
                source = source,
                stopId = fav.stopId,
                name = fav.name,
                code = fav.code,
                lat = fav.lat,
                lon = fav.lon,
                mode = TransitMode.entries.firstOrNull { it.name == fav.modeName } ?: TransitMode.RAPID_BUS
            )
        selectStop(stop, focusMap = true)
    }

    fun consumeMapFocusTarget() {
        _uiState.update { it.copy(mapFocusTarget = null) }
    }

    fun getNearbyStops(limit: Int = 25): List<NearbyStopItem> {
        val state = _uiState.value
        val refLat = state.userLocation?.lat ?: TransitUtils.KL_SENTRAL_LAT
        val refLon = state.userLocation?.lon ?: TransitUtils.KL_SENTRAL_LON
        return state.allStops
            .asSequence()
            .map { stop ->
                val dist = TransitUtils.haversineMeters(refLat, refLon, stop.lat, stop.lon)
                stop to dist
            }
            .sortedBy { it.second }
            .take(limit)
            .map { (stop, dist) ->
                NearbyStopItem(
                    stop = stop,
                    distanceMeters = dist,
                    servingRoutes = repository.getRoutesForStop(staticFeeds[stop.source], stop.stopId).take(5)
                )
            }
            .toList()
    }

    fun getRoutesForStop(stop: TransitStop): List<TransitRoute> {
        return repository.getRoutesForStop(staticFeeds[stop.source], stop.stopId)
    }

    fun getNextArrivalForStop(stopKey: String, sourceId: String, stopId: String): ArrivalEstimate? {
        val source = FeedSource.fromId(sourceId) ?: return null
        val staticData = staticFeeds[source] ?: return null
        val stop = staticData.stops[stopId] ?: return null
        return repository.computeStopArrivals(stop, staticData, _uiState.value.liveVehicles).firstOrNull()
    }

    fun countActiveVehiclesForRoute(routeKey: String): Int {
        val s = _uiState.value
        return (s.liveVehicles + s.scheduledRailVehicles).count { it.routeKey == routeKey }
    }

    fun getStaticRailPolylines(): List<Pair<Long, List<LatLngPoint>>> {
        val rail = staticFeeds[FeedSource.RAPID_RAIL_KL] ?: return emptyList()
        val result = ArrayList<Pair<Long, List<LatLngPoint>>>()
        rail.routes.values.forEach { route ->
            rail.routeRepresentativeShapes[route.routeId].orEmpty().forEach { shapeId ->
                val pts = rail.shapes[shapeId]
                if (pts != null && pts.size >= 2) {
                    result.add(route.colorHex to pts)
                }
            }
        }
        return result
    }

    fun getVisibleRailStops(): List<TransitStop> {
        return staticFeeds[FeedSource.RAPID_RAIL_KL]?.stops?.values?.toList().orEmpty()
    }

    fun toggleFavoriteRoute(route: TransitRoute) {
        viewModelScope.launch {
            favoritesStore.toggleRoute(
                FavoriteRoute(
                    routeKey = route.key,
                    sourceId = route.source.id,
                    routeId = route.routeId,
                    displayTitle = route.displayTitle,
                    longName = route.longName,
                    modeName = route.mode.name,
                    colorHex = route.colorHex
                )
            )
        }
    }

    fun toggleFavoriteRoute(fav: FavoriteRoute) {
        viewModelScope.launch { favoritesStore.toggleRoute(fav) }
    }

    fun toggleFavoriteStop(stop: TransitStop) {
        viewModelScope.launch {
            favoritesStore.toggleStop(
                FavoriteStop(
                    stopKey = stop.key,
                    sourceId = stop.source.id,
                    stopId = stop.stopId,
                    name = stop.name,
                    code = stop.code,
                    lat = stop.lat,
                    lon = stop.lon,
                    modeName = stop.mode.name
                )
            )
        }
    }

    fun toggleFavoriteStop(fav: FavoriteStop) {
        viewModelScope.launch { favoritesStore.toggleStop(fav) }
    }

    @SuppressLint("MissingPermission")
    fun refreshUserLocation(hasPermission: Boolean, recenterMap: Boolean = false) {
        _uiState.update { it.copy(hasLocationPermission = hasPermission) }
        if (!hasPermission) return
        val lm = getApplication<Application>().getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        var best: Location? = null
        providers.forEach { provider ->
            runCatching {
                val loc = lm.getLastKnownLocation(provider)
                if (loc != null && (best == null || loc.time > best!!.time)) {
                    best = loc
                }
            }
        }
        best?.let { loc ->
            val point = LatLngPoint(loc.latitude, loc.longitude)
            _uiState.update {
                it.copy(
                    userLocation = point,
                    mapFocusTarget = if (recenterMap) MapFocusTarget(point.lat, point.lon, 14.5) else it.mapFocusTarget
                )
            }
        }
    }
}
