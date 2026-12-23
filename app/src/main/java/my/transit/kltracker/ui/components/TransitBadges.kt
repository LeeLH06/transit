package my.transit.kltracker.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.transit.kltracker.data.model.TransitMode
import my.transit.kltracker.ui.theme.TransitColors

@Composable
fun LiveBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = TransitColors.LiveGreen.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, TransitColors.LiveGreen.copy(alpha = 0.45f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(TransitColors.LiveGreen)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "LIVE GPS",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp),
                color = TransitColors.LiveGreen
            )
        }
    }
}

@Composable
fun ScheduledBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = TransitColors.ScheduledAmber.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, TransitColors.ScheduledAmber.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SCHEDULED",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp),
                color = TransitColors.ScheduledAmber
            )
        }
    }
}

@Composable
fun RoutePill(
    label: String,
    colorHex: Long,
    modifier: Modifier = Modifier,
    outlined: Boolean = false
) {
    val bg = Color(colorHex)
    val contentColor = if (outlined) bg else if (bg.luminance() > 0.55f) Color(0xFF0F172A) else Color.White

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(8.dp),
        color = if (outlined) bg.copy(alpha = 0.12f) else bg,
        border = if (outlined) BorderStroke(1.dp, bg.copy(alpha = 0.7f)) else null
    ) {
        Text(
            text = label.take(10),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = contentColor,
            maxLines = 1
        )
    }
}

@Composable
fun ModeFilterRow(
    selectedModes: Set<TransitMode>,
    onToggleMode: (TransitMode) -> Unit,
    onSelectAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val allSelected = selectedModes.size == TransitMode.entries.size
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilterChip(
                selected = allSelected,
                onClick = onSelectAll,
                label = { Text("All", maxLines = 1) },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    selectedContainerColor = MaterialTheme.colorScheme.onSurface,
                    selectedLabelColor = MaterialTheme.colorScheme.surface
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = allSelected,
                    borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                )
            )
        }
        items(TransitMode.entries) { mode ->
            val selected = selectedModes.contains(mode)
            val modeColor = Color(mode.defaultColorHex)
            FilterChip(
                selected = selected && !allSelected,
                onClick = { onToggleMode(mode) },
                label = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(modeColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (mode.isLiveGpsSupported) mode.shortLabel else "${mode.shortLabel} (Est.)",
                            maxLines = 1
                        )
                    }
                },
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    selectedContainerColor = modeColor.copy(alpha = 0.18f),
                    selectedLabelColor = MaterialTheme.colorScheme.onSurface
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected && !allSelected,
                    borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                    selectedBorderColor = modeColor
                )
            )
        }
    }
}
