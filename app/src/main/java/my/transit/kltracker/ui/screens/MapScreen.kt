package my.transit.kltracker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import my.transit.kltracker.data.model.FavoriteRoute
import my.transit.kltracker.data.model.FavoriteStop
import my.transit.kltracker.data.model.TransitMode
import my.transit.kltracker.data.model.VehicleMarker
import my.transit.kltracker.data.util.TransitUtils
import my.transit.kltracker.ui.components.LiveBadge
import my.transit.kltracker.ui.components.MapMarkerFactory
import my.transit.kltracker.ui.components.ModeFilterRow
import my.transit.kltracker.ui.components.RoutePill
import my.transit.kltracker.ui.components.ScheduledBadge
import my.transit.kltracker.ui.theme.TransitColors
import my.transit.kltracker.ui.viewmodel.MainViewModel
import my.transit.kltracker.ui.viewmodel.TransitUiState
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

@Composable
fun MapScreen(
    state: TransitUiState,
    visibleVehicles: List<VehicleMarker>,
    favoriteRoutes: List<FavoriteRoute>,
    favoriteStops: List<FavoriteStop>,
    viewModel: MainViewModel,
    onOpenSearch: () -> Unit,
    onRequestLocation: () -> Unit,
    onOpenFeedStatus: () -> Unit
) {
    val context = LocalContext.current
    var showLayersMenu by remember { mutableStateOf(false) }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(12.0)
            controller.setCenter(GeoPoint(TransitUtils.KL_SENTRAL_LAT, TransitUtils.KL_SENTRAL_LON))
        }
    }

    DisposableEffect(Unit) {
        mapView.onResume()
        onDispose {
            mapView.onPause()
            mapView.onDetach()
        }
    }

    LaunchedEffect(state.mapFocusTarget) {
        val target = state.mapFocusTarget ?: return@LaunchedEffect
        mapView.controller.animateTo(GeoPoint(target.lat, target.lon), target.zoom, 450L)
        viewModel.consumeMapFocusTarget()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize(),
            update = { map ->
                val overlaySignature = listOf(
                    visibleVehicles.map { "${it.id}:${it.lat}:${it.lon}:${it.isScheduledEstimate}" }.hashCode(),
                    state.selectedRouteKey,
                    state.selectedRoutePolylines.size,
                    state.selectedVehicle?.id,
                    state.showRouteLines,
                    state.showStops,
                    state.showScheduledRail,
                    state.selectedModes,
                    state.userLocation,
                    state.allStops.size
                )
                if (map.tag == overlaySignature) return@AndroidView
                map.tag = overlaySignature

                map.overlays.clear()

                // 1. Base rail network polylines (MRT/LRT/Monorail) when showing routes
                if (state.showRouteLines && state.selectedRouteKey == null) {
                    val showRailLines = state.selectedModes.any {
                        it == TransitMode.MRT || it == TransitMode.LRT || it == TransitMode.MONORAIL
                    }
                    if (showRailLines) {
                        viewModel.getStaticRailPolylines().forEach { (colorHex, pts) ->
                            val line = Polyline(map).apply {
                                setPoints(pts.map { GeoPoint(it.lat, it.lon) })
                                outlinePaint.color = (colorHex and 0x00FFFFFFL or 0xAA000000L).toInt()
                                outlinePaint.strokeWidth = 6f
                                isGeodesic = false
                            }
                            map.overlays.add(line)
                        }
                    }
                }

                // 2. Highlighted selected route polylines
                if (state.selectedRoutePolylines.isNotEmpty() && state.selectedRoute != null) {
                    val routeColor = state.selectedRoute.colorHex.toInt()
                    state.selectedRoutePolylines.forEach { pts ->
                        val line = Polyline(map).apply {
                            setPoints(pts.map { GeoPoint(it.lat, it.lon) })
                            outlinePaint.color = routeColor
                            outlinePaint.strokeWidth = 10f
                        }
                        map.overlays.add(line)
                    }
                }

                // 3. Rail station markers (kept clean & responsive)
                if (state.showStops) {
                    val railStops = viewModel.getVisibleRailStops()
                    railStops.forEach { stop ->
                        val matchesMode = state.selectedRouteKey != null || state.selectedModes.contains(stop.mode)
                        if (matchesMode) {
                            val marker = Marker(map).apply {
                                position = GeoPoint(stop.lat, stop.lon)
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                                icon = MapMarkerFactory.stopDrawable(context, stop.mode.defaultColorHex, isRail = true)
                                title = stop.name
                                setOnMarkerClickListener { _, _ ->
                                    viewModel.selectStop(stop)
                                    true
                                }
                            }
                            map.overlays.add(marker)
                        }
                    }
                }

                // 4. User GPS dot if available
                state.userLocation?.let { loc ->
                    val userMarker = Marker(map).apply {
                        position = GeoPoint(loc.lat, loc.lon)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = MapMarkerFactory.stopDrawable(context, 0xFF0284C7L, isRail = true)
                        title = "You are here"
                    }
                    map.overlays.add(userMarker)
                }

                // 5. Vehicle markers (cap very dense zoomed-out views for smooth scrolling)
                val maxMarkers = if (state.selectedRouteKey != null) 250 else 180
                val markersToDraw = if (visibleVehicles.size <= maxMarkers) {
                    visibleVehicles
                } else {
                    // Prioritize currently selected vehicle & rail/KTM, then evenly sample buses
                    val selected = visibleVehicles.filter { it.id == state.selectedVehicle?.id }
                    val rest = visibleVehicles.filter { it.id != state.selectedVehicle?.id }.take(maxMarkers - selected.size)
                    selected + rest
                }

                markersToDraw.forEach { v ->
                    val isSelected = state.selectedVehicle?.id == v.id
                    val marker = Marker(map).apply {
                        position = GeoPoint(v.lat, v.lon)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        icon = MapMarkerFactory.vehicleDrawable(
                            context = context,
                            label = v.routeLabel,
                            colorHex = v.colorHex,
                            isScheduled = v.isScheduledEstimate,
                            isSelected = isSelected
                        )
                        title = v.routeLabel
                        setOnMarkerClickListener { _, _ ->
                            viewModel.selectVehicle(v)
                            true
                        }
                    }
                    map.overlays.add(marker)
                }

                map.invalidate()
            }
        )

        // Top floating header: search bar + mode chips + status pill
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 8.dp)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .clickable(onClick = onOpenSearch),
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 4.dp,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Search bus, MRT, LRT, KTM or stop…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (state.isRefreshingLive || state.isInitialLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            ModeFilterRow(
                selectedModes = state.selectedModes,
                onToggleMode = viewModel::toggleMode,
                onSelectAll = viewModel::selectAllModes
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Compact live status + legend pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val liveCount = visibleVehicles.count { !it.isScheduledEstimate }
                val schedCount = visibleVehicles.count { it.isScheduledEstimate }
                val hasError = state.feedStatuses.values.any { it.errorMessage != null }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    shadowElevation = 2.dp,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    border = BorderStroke(
                        1.dp,
                        if (hasError) TransitColors.ErrorRed.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier.clickable(onClick = onOpenFeedStatus)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (hasError) TransitColors.ErrorRed else TransitColors.LiveGreen)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (state.isInitialLoading) {
                                "Loading Klang Valley feeds…"
                            } else {
                                "$liveCount live • $schedCount est."
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (state.lastLiveSyncMillis > 0L) {
                            Text(
                                text = " • ${TransitUtils.formatMillisAsClock(state.lastLiveSyncMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Right-side map control FAB stack
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = if (state.selectedRoute != null) 96.dp else 18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box {
                SmallFloatingActionButton(
                    onClick = { showLayersMenu = true },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) {
                    Icon(Icons.Rounded.Layers, contentDescription = "Map layers")
                }
                DropdownMenu(
                    expanded = showLayersMenu,
                    onDismissRequest = { showLayersMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Route lines") },
                        trailingIcon = {
                            Switch(checked = state.showRouteLines, onCheckedChange = { viewModel.toggleShowRouteLines() })
                        },
                        onClick = { viewModel.toggleShowRouteLines() }
                    )
                    DropdownMenuItem(
                        text = { Text("Rail stations") },
                        trailingIcon = {
                            Switch(checked = state.showStops, onCheckedChange = { viewModel.toggleShowStops() })
                        },
                        onClick = { viewModel.toggleShowStops() }
                    )
                    DropdownMenuItem(
                        text = { Text("Scheduled MRT/LRT/MR") },
                        trailingIcon = {
                            Switch(checked = state.showScheduledRail, onCheckedChange = { viewModel.toggleShowScheduledRail() })
                        },
                        onClick = { viewModel.toggleShowScheduledRail() }
                    )
                }
            }

            SmallFloatingActionButton(
                onClick = { viewModel.refreshLiveVehicles() },
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh live locations")
            }

            SmallFloatingActionButton(
                onClick = onRequestLocation,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(Icons.Rounded.MyLocation, contentDescription = "Center on my location")
            }
        }

        // Focused route banner at bottom when a route is selected
        state.selectedRoute?.let { route ->
            val isFav = favoriteRoutes.any { it.routeKey == route.key }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RoutePill(
                        label = route.displayTitle,
                        colorHex = route.colorHex,
                        outlined = !route.mode.isLiveGpsSupported
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = route.longName.ifBlank { route.mode.label },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (route.mode.isLiveGpsSupported) LiveBadge() else ScheduledBadge()
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${visibleVehicles.size} active",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = { viewModel.toggleFavoriteRoute(route) }) {
                        Icon(
                            imageVector = if (isFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = "Favorite route",
                            tint = if (isFav) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = viewModel::clearSelectedRoute) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear route")
                    }
                }
            }
        }
    }

    // Bottom sheet: tapped vehicle details
    state.selectedVehicle?.let { vehicle ->
        VehicleDetailSheet(
            vehicle = vehicle,
            isFavoriteRoute = favoriteRoutes.any { it.routeKey == vehicle.routeKey },
            onToggleFavoriteRoute = {
                val route = state.selectedRoute ?: my.transit.kltracker.data.model.TransitRoute(
                    key = vehicle.routeKey,
                    source = vehicle.source,
                    routeId = vehicle.routeId.ifBlank { vehicle.routeLabel },
                    shortName = vehicle.routeLabel,
                    longName = vehicle.routeLongName,
                    mode = vehicle.mode,
                    colorHex = vehicle.colorHex
                )
                viewModel.toggleFavoriteRoute(route)
            },
            onClearRouteFilter = viewModel::clearSelectedRoute,
            onDismiss = { viewModel.selectVehicle(null) }
        )
    }

    // Bottom sheet: tapped stop arrivals
    state.selectedStop?.let { stop ->
        StopArrivalsSheet(
            stop = stop,
            arrivals = state.selectedStopArrivals,
            servingRoutes = state.selectedStopRoutes,
            isFavoriteStop = favoriteStops.any { it.stopKey == stop.key },
            onToggleFavoriteStop = { viewModel.toggleFavoriteStop(stop) },
            onSelectRoute = { route ->
                viewModel.selectRoute(route, focusMap = true)
            },
            onShowOnMap = {
                viewModel.selectStop(stop, focusMap = true)
            },
            onDismiss = { viewModel.selectStop(null) }
        )
    }
}
