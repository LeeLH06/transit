package my.transit.kltracker

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import my.transit.kltracker.ui.screens.ExploreScreen
import my.transit.kltracker.ui.screens.FavoritesScreen
import my.transit.kltracker.ui.screens.FeedStatusDialog
import my.transit.kltracker.ui.screens.MapScreen
import my.transit.kltracker.ui.theme.KLTransitTheme
import my.transit.kltracker.ui.viewmodel.MainViewModel

private enum class AppTab(val label: String, val icon: ImageVector) {
    MAP("Map", Icons.Rounded.Map),
    EXPLORE("Explore", Icons.Rounded.Explore),
    FAVORITES("Favorites", Icons.Rounded.Star)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KLTransitTheme {
                KLTransitRoot()
            }
        }
    }
}

@Composable
private fun KLTransitRoot(viewModel: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val visibleVehicles by viewModel.visibleVehicles.collectAsStateWithLifecycle()
    val favoriteRoutes by viewModel.favoriteRoutes.collectAsStateWithLifecycle()
    val favoriteStops by viewModel.favoriteStops.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.MAP) }
    var showFeedStatusDialog by remember { mutableStateOf(false) }

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.refreshUserLocation(hasPermission = granted, recenterMap = granted)
    }

    LaunchedEffect(Unit) {
        if (hasLocationPermission()) {
            viewModel.refreshUserLocation(hasPermission = true, recenterMap = false)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onForegroundChanged(true)
                Lifecycle.Event.ON_STOP -> viewModel.onForegroundChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val requestLocation: () -> Unit = {
        if (hasLocationPermission()) {
            viewModel.refreshUserLocation(hasPermission = true, recenterMap = true)
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            when (currentTab) {
                AppTab.MAP -> MapScreen(
                    state = state,
                    visibleVehicles = visibleVehicles,
                    favoriteRoutes = favoriteRoutes,
                    favoriteStops = favoriteStops,
                    viewModel = viewModel,
                    onOpenSearch = { currentTab = AppTab.EXPLORE },
                    onRequestLocation = requestLocation,
                    onOpenFeedStatus = { showFeedStatusDialog = true }
                )

                AppTab.EXPLORE -> ExploreScreen(
                    state = state,
                    favoriteRoutes = favoriteRoutes,
                    favoriteStops = favoriteStops,
                    viewModel = viewModel,
                    onRequestLocation = requestLocation,
                    onOpenRouteOnMap = { route ->
                        viewModel.selectRoute(route, focusMap = true)
                        currentTab = AppTab.MAP
                    },
                    onOpenStopOnMap = { stop ->
                        viewModel.selectStop(stop, focusMap = true)
                        currentTab = AppTab.MAP
                    }
                )

                AppTab.FAVORITES -> FavoritesScreen(
                    favoriteRoutes = favoriteRoutes,
                    favoriteStops = favoriteStops,
                    viewModel = viewModel,
                    onOpenFavoriteRoute = { fav ->
                        viewModel.focusOnFavoriteRoute(fav)
                        currentTab = AppTab.MAP
                    },
                    onOpenFavoriteStop = { fav ->
                        viewModel.focusOnFavoriteStop(fav)
                        currentTab = AppTab.MAP
                    }
                )
            }
        }
    }

    if (showFeedStatusDialog) {
        FeedStatusDialog(
            statuses = state.feedStatuses,
            onRefreshLive = { viewModel.refreshLiveVehicles() },
            onRefreshStatic = { viewModel.reloadAll(forceStaticRefresh = true) },
            onDismiss = { showFeedStatusDialog = false }
        )
    }
}
