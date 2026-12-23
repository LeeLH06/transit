package my.transit.kltracker.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import my.transit.kltracker.data.model.FavoriteRoute
import my.transit.kltracker.data.model.FavoriteStop
import my.transit.kltracker.data.model.TransitRoute
import my.transit.kltracker.data.model.TransitStop
import my.transit.kltracker.data.util.TransitUtils
import my.transit.kltracker.ui.components.LiveBadge
import my.transit.kltracker.ui.components.ModeFilterRow
import my.transit.kltracker.ui.components.RoutePill
import my.transit.kltracker.ui.components.ScheduledBadge
import my.transit.kltracker.ui.viewmodel.MainViewModel
import my.transit.kltracker.ui.viewmodel.TransitUiState

@Composable
fun ExploreScreen(
    state: TransitUiState,
    favoriteRoutes: List<FavoriteRoute>,
    favoriteStops: List<FavoriteStop>,
    viewModel: MainViewModel,
    onRequestLocation: () -> Unit,
    onOpenRouteOnMap: (TransitRoute) -> Unit,
    onOpenStopOnMap: (TransitStop) -> Unit
) {
    val query = state.searchQuery.trim()
    val filteredRoutes = remember(state.allRoutes, state.selectedModes, query) {
        state.allRoutes.filter { route ->
            state.selectedModes.contains(route.mode) && (
                query.isEmpty() ||
                    route.displayTitle.contains(query, ignoreCase = true) ||
                    route.longName.contains(query, ignoreCase = true) ||
                    route.routeId.contains(query, ignoreCase = true) ||
                    route.mode.label.contains(query, ignoreCase = true)
                )
        }.take(60)
    }

    val nearbyStops = remember(state.allStops, state.userLocation, state.selectedModes) {
        viewModel.getNearbyStops(limit = 30)
            .filter { state.selectedModes.contains(it.stop.mode) }
            .take(15)
    }

    val searchedStops = remember(state.allStops, state.selectedModes, query) {
        if (query.isEmpty()) emptyList()
        else state.allStops.filter { stop ->
            state.selectedModes.contains(stop.mode) && (
                stop.name.contains(query, ignoreCase = true) ||
                    stop.code.contains(query, ignoreCase = true) ||
                    stop.stopId.contains(query, ignoreCase = true)
                )
        }.take(30)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                text = "Explore Klang Valley",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateSearchQuery,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Route (T786, KGL, KJ) or stop name…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                )
            )
        }

        ModeFilterRow(
            selectedModes = state.selectedModes,
            onToggleMode = viewModel::toggleMode,
            onSelectAll = viewModel::selectAllModes
        )

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Location prompt banner if no permission yet
            if (!state.hasLocationPermission && query.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.MyLocation,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Showing stops near KL Sentral. Enable GPS for nearby stops.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onRequestLocation) {
                                Text("Enable")
                            }
                        }
                    }
                }
            }

            if (query.isNotEmpty() && searchedStops.isNotEmpty()) {
                item {
                    Text(
                        text = "Matching Stops & Stations",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                    )
                }
                items(searchedStops, key = { "search_stop:${it.key}" }) { stop ->
                    val isFav = favoriteStops.any { it.stopKey == stop.key }
                    StopCardRow(
                        stop = stop,
                        subtitle = stop.mode.label + if (stop.code.isNotBlank()) " • ${stop.code}" else "",
                        servingRoutes = viewModel.getRoutesForStop(stop).take(4),
                        isFavorite = isFav,
                        onToggleFavorite = { viewModel.toggleFavoriteStop(stop) },
                        onClick = { viewModel.selectStop(stop) }
                    )
                }
            }

            if (query.isEmpty() && nearbyStops.isNotEmpty()) {
                item {
                    Text(
                        text = if (state.userLocation != null) "Nearby Stops" else "Stations near KL Sentral",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                    )
                }
                items(nearbyStops, key = { "nearby:${it.stop.key}" }) { item ->
                    val isFav = favoriteStops.any { it.stopKey == item.stop.key }
                    StopCardRow(
                        stop = item.stop,
                        subtitle = "${TransitUtils.formatDistance(item.distanceMeters)} • ${item.stop.mode.label}",
                        servingRoutes = item.servingRoutes,
                        isFavorite = isFav,
                        onToggleFavorite = { viewModel.toggleFavoriteStop(item.stop) },
                        onClick = { viewModel.selectStop(item.stop) }
                    )
                }
            }

            item {
                Text(
                    text = if (query.isEmpty()) "All Routes (${filteredRoutes.size})" else "Matching Routes (${filteredRoutes.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
                )
            }

            if (filteredRoutes.isEmpty()) {
                item {
                    Text(
                        text = if (state.isInitialLoading) "Loading routes from data.gov.my…" else "No matching routes found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                }
            } else {
                items(filteredRoutes, key = { "route:${it.key}" }) { route ->
                    val isFav = favoriteRoutes.any { it.routeKey == route.key }
                    val activeCount = viewModel.countActiveVehiclesForRoute(route.key)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenRouteOnMap(route) },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RoutePill(
                                label = route.displayTitle,
                                colorHex = route.colorHex,
                                outlined = !route.mode.isLiveGpsSupported
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = route.longName.ifBlank { route.mode.label },
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (route.mode.isLiveGpsSupported) LiveBadge() else ScheduledBadge()
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "$activeCount active",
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
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    // Open stop arrivals modal directly inside Explore tab
    state.selectedStop?.let { stop ->
        StopArrivalsSheet(
            stop = stop,
            arrivals = state.selectedStopArrivals,
            servingRoutes = state.selectedStopRoutes,
            isFavoriteStop = favoriteStops.any { it.stopKey == stop.key },
            onToggleFavoriteStop = { viewModel.toggleFavoriteStop(stop) },
            onSelectRoute = { route ->
                viewModel.selectStop(null)
                onOpenRouteOnMap(route)
            },
            onShowOnMap = { onOpenStopOnMap(stop) },
            onDismiss = { viewModel.selectStop(null) }
        )
    }
}

@Composable
private fun StopCardRow(
    stop: TransitStop,
    subtitle: String,
    servingRoutes: List<TransitRoute>,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.LocationOn,
                contentDescription = null,
                tint = Color(stop.mode.defaultColorHex),
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stop.name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (servingRoutes.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        servingRoutes.forEach { r ->
                            RoutePill(label = r.displayTitle, colorHex = r.colorHex)
                        }
                    }
                }
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = "Favorite stop",
                    tint = if (isFavorite) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
