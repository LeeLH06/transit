package my.transit.kltracker.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import my.transit.kltracker.data.model.FavoriteRoute
import my.transit.kltracker.data.model.FavoriteStop
import my.transit.kltracker.data.model.TransitMode
import my.transit.kltracker.ui.components.LiveBadge
import my.transit.kltracker.ui.components.RoutePill
import my.transit.kltracker.ui.components.ScheduledBadge
import my.transit.kltracker.ui.theme.TransitColors
import my.transit.kltracker.ui.viewmodel.MainViewModel

@Composable
fun FavoritesScreen(
    favoriteRoutes: List<FavoriteRoute>,
    favoriteStops: List<FavoriteStop>,
    viewModel: MainViewModel,
    onOpenFavoriteRoute: (FavoriteRoute) -> Unit,
    onOpenFavoriteStop: (FavoriteStop) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Text(
            text = "Favorites",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        )

        if (favoriteRoutes.isEmpty() && favoriteStops.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.StarOutline,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No favorites saved yet",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tap the star on any RapidKL bus, MRT, LRT, KTM route or stop to see live counts and arrival countdowns here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (favoriteStops.isNotEmpty()) {
                item {
                    Text(
                        text = "Saved Stops & Stations",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                items(favoriteStops, key = { "fav_stop:${it.stopKey}" }) { fav ->
                    val next = viewModel.getNextArrivalForStop(fav.stopKey, fav.sourceId, fav.stopId)
                    val mode = TransitMode.entries.firstOrNull { it.name == fav.modeName } ?: TransitMode.RAPID_BUS
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenFavoriteStop(fav) },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOn,
                                contentDescription = null,
                                tint = Color(mode.defaultColorHex),
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = fav.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (next != null) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        RoutePill(label = next.routeLabel, colorHex = next.colorHex, outlined = !next.isLive)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (next.minutesAway <= 0) "Due now" else "in ${next.minutesAway} min",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (next.isLive) TransitColors.LiveGreen else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                } else {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { viewModel.toggleFavoriteStop(fav) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove favorite")
                            }
                        }
                    }
                }
            }

            if (favoriteRoutes.isNotEmpty()) {
                item {
                    Text(
                        text = "Saved Routes",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                    )
                }
                items(favoriteRoutes, key = { "fav_route:${it.routeKey}" }) { fav ->
                    val mode = TransitMode.entries.firstOrNull { it.name == fav.modeName } ?: TransitMode.RAPID_BUS
                    val activeCount = viewModel.countActiveVehiclesForRoute(fav.routeKey)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenFavoriteRoute(fav) },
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
                                label = fav.displayTitle,
                                colorHex = fav.colorHex,
                                outlined = !mode.isLiveGpsSupported
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = fav.longName.ifBlank { mode.label },
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (mode.isLiveGpsSupported) LiveBadge() else ScheduledBadge()
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "$activeCount active now",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = { viewModel.toggleFavoriteRoute(fav) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove favorite")
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
