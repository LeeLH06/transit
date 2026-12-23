package my.transit.kltracker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import my.transit.kltracker.data.model.ArrivalEstimate
import my.transit.kltracker.data.model.FeedSource
import my.transit.kltracker.data.model.FeedStatus
import my.transit.kltracker.data.model.TransitRoute
import my.transit.kltracker.data.model.TransitStop
import my.transit.kltracker.data.model.VehicleMarker
import my.transit.kltracker.data.util.TransitUtils
import my.transit.kltracker.ui.components.LiveBadge
import my.transit.kltracker.ui.components.RoutePill
import my.transit.kltracker.ui.components.ScheduledBadge
import my.transit.kltracker.ui.theme.TransitColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleDetailSheet(
    vehicle: VehicleMarker,
    isFavoriteRoute: Boolean,
    onToggleFavoriteRoute: () -> Unit,
    onClearRouteFilter: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RoutePill(
                    label = vehicle.routeLabel,
                    colorHex = vehicle.colorHex,
                    outlined = vehicle.isScheduledEstimate
                )
                Spacer(modifier = Modifier.width(10.dp))
                if (vehicle.isScheduledEstimate) ScheduledBadge() else LiveBadge()
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onToggleFavoriteRoute) {
                    Icon(
                        imageVector = if (isFavoriteRoute) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "Favorite route",
                        tint = if (isFavoriteRoute) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = vehicle.headsign.ifBlank { vehicle.routeLongName.ifBlank { vehicle.mode.label } },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${vehicle.mode.label} • ${vehicle.source.displayName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (vehicle.isScheduledEstimate) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = TransitColors.ScheduledAmber.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, TransitColors.ScheduledAmber.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Estimated position from official GTFS static timetable. Live GPS train coordinates for MRT/LRT/Monorail are not yet published on data.gov.my.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(12.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DetailRow(
                        icon = Icons.Rounded.LocationOn,
                        label = "Status",
                        value = if (vehicle.currentStopName.isNotBlank()) {
                            "${vehicle.currentStatus} ${vehicle.currentStopName}"
                        } else {
                            vehicle.currentStatus
                        }
                    )
                    if (!vehicle.isScheduledEstimate) {
                        DetailRow(
                            icon = Icons.Rounded.DirectionsBus,
                            label = "Vehicle ID",
                            value = vehicle.vehicleLabel.ifBlank { "Unknown" }
                        )
                        DetailRow(
                            icon = Icons.Rounded.Speed,
                            label = "Speed",
                            value = vehicle.speedKmh?.let { String.format("%.0f km/h", it) } ?: "—"
                        )
                        DetailRow(
                            icon = Icons.Rounded.Schedule,
                            label = "Last GPS ping",
                            value = if (vehicle.timestampSeconds > 0L) {
                                TransitUtils.formatMillisAsClock(vehicle.timestampSeconds * 1000L)
                            } else "Live"
                        )
                    } else {
                        DetailRow(
                            icon = Icons.Rounded.Schedule,
                            label = "Next station",
                            value = vehicle.currentStopName.ifBlank { "On route" }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onClearRouteFilter()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Show All Routes")
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Keep Tracking")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StopArrivalsSheet(
    stop: TransitStop,
    arrivals: List<ArrivalEstimate>,
    servingRoutes: List<TransitRoute>,
    isFavoriteStop: Boolean,
    onToggleFavoriteStop: () -> Unit,
    onSelectRoute: (TransitRoute) -> Unit,
    onShowOnMap: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(stop.mode.defaultColorHex))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stop.mode.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (stop.code.isNotBlank()) {
                    Text(
                        text = " • ${stop.code}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = onToggleFavoriteStop) {
                    Icon(
                        imageVector = if (isFavoriteStop) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "Favorite stop",
                        tint = if (isFavoriteStop) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close")
                }
            }

            Text(
                text = stop.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (servingRoutes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(servingRoutes.take(12), key = { it.key }) { route ->
                        RoutePill(
                            label = route.displayTitle,
                            colorHex = route.colorHex,
                            modifier = Modifier.clickable { onSelectRoute(route) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Upcoming Arrivals",
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(onClick = onShowOnMap) {
                    Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("View on Map")
                }
            }

            HorizontalDivider(modifier = Modifier.padding(bottom = 8.dp))

            if (arrivals.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No upcoming vehicles or scheduled trips in the next 2 hours.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(arrivals, key = { it.id }) { est ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RoutePill(
                                    label = est.routeLabel,
                                    colorHex = est.colorHex,
                                    outlined = !est.isLive
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = est.headsign.ifBlank { est.mode.label },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (est.isLive) LiveBadge() else ScheduledBadge()
                                        est.distanceMeters?.let { d ->
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = TransitUtils.formatDistance(d),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = if (est.minutesAway <= 0) "Due" else "${est.minutesAway} min",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (est.isLive) TransitColors.LiveGreen else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = est.arrivalClockText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FeedStatusDialog(
    statuses: Map<FeedSource, FeedStatus>,
    onRefreshLive: () -> Unit,
    onRefreshStatic: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Data Feeds (data.gov.my)", style = MaterialTheme.typography.titleLarge)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Live GPS updates every 20s. MRT, LRT, and Monorail currently use official GTFS static schedules.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FeedSource.entries.forEach { source ->
                    val st = statuses[source]
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = source.displayName,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                if (st?.isScheduledOnly == true) ScheduledBadge() else LiveBadge()
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            val summary = when {
                                st == null || st.isLoading -> "Loading…"
                                st.errorMessage != null -> "Error: ${st.errorMessage}"
                                st.isScheduledOnly -> "${st.count} scheduled active trips"
                                else -> "${st.count} live vehicles • ${TransitUtils.formatMillisAsClock(st.lastUpdatedMillis)}"
                            }
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (st?.errorMessage != null) TransitColors.ErrorRed else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                onRefreshStatic()
                onDismiss()
            }) {
                Text("Reload Schedules")
            }
        },
        confirmButton = {
            Button(onClick = {
                onRefreshLive()
                onDismiss()
            }) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Refresh Live")
            }
        }
    )
}

@Composable
private fun DetailRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(90.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
