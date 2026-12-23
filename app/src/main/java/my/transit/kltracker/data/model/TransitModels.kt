package my.transit.kltracker.data.model

enum class FeedSource(
    val id: String,
    val displayName: String,
    val staticUrl: String,
    val realtimeUrl: String?
) {
    RAPID_BUS_KL(
        id = "rapid-bus-kl",
        displayName = "RapidKL Bus",
        staticUrl = "https://api.data.gov.my/gtfs-static/prasarana?category=rapid-bus-kl",
        realtimeUrl = "https://api.data.gov.my/gtfs-realtime/vehicle-position/prasarana?category=rapid-bus-kl"
    ),
    MRT_FEEDER(
        id = "rapid-bus-mrtfeeder",
        displayName = "MRT Feeder Bus",
        staticUrl = "https://api.data.gov.my/gtfs-static/prasarana?category=rapid-bus-mrtfeeder",
        realtimeUrl = "https://api.data.gov.my/gtfs-realtime/vehicle-position/prasarana?category=rapid-bus-mrtfeeder"
    ),
    KTMB(
        id = "ktmb",
        displayName = "KTM",
        staticUrl = "https://api.data.gov.my/gtfs-static/ktmb",
        realtimeUrl = "https://api.data.gov.my/gtfs-realtime/vehicle-position/ktmb"
    ),
    RAPID_RAIL_KL(
        id = "rapid-rail-kl",
        displayName = "Rapid Rail KL",
        staticUrl = "https://api.data.gov.my/gtfs-static/prasarana?category=rapid-rail-kl",
        realtimeUrl = null // Static schedules only on data.gov.my currently
    );

    companion object {
        fun fromId(id: String): FeedSource? = entries.firstOrNull { it.id == id }
    }
}

enum class TransitMode(
    val label: String,
    val shortLabel: String,
    val defaultColorHex: Long,
    val isLiveGpsSupported: Boolean
) {
    RAPID_BUS("RapidKL Bus", "Bus", 0xFF0077B6, true),
    MRT_FEEDER("MRT Feeder", "Feeder", 0xFF00A896, true),
    KTM("KTM", "KTM", 0xFF1C5AA6, true),
    MRT("MRT", "MRT", 0xFF107C41, false),
    LRT("LRT", "LRT", 0xFFE03A3E, false),
    MONORAIL("Monorail", "Monorail", 0xFF76B800, false)
}

data class LatLngPoint(
    val lat: Double,
    val lon: Double
)

data class TransitRoute(
    val key: String, // "${source.id}:$routeId"
    val source: FeedSource,
    val routeId: String,
    val shortName: String,
    val longName: String,
    val mode: TransitMode,
    val colorHex: Long
) {
    val displayTitle: String
        get() = if (shortName.isNotBlank()) shortName else longName.ifBlank { routeId }
}

data class TransitStop(
    val key: String, // "${source.id}:$stopId"
    val source: FeedSource,
    val stopId: String,
    val name: String,
    val code: String,
    val lat: Double,
    val lon: Double,
    val mode: TransitMode
)

data class TripInfo(
    val tripId: String,
    val routeId: String,
    val serviceId: String,
    val headsign: String,
    val shapeId: String,
    val directionId: Int
)

data class ScheduledStopTime(
    val tripId: String,
    val routeId: String,
    val stopId: String,
    val stopSequence: Int,
    val arrivalSeconds: Int,
    val departureSeconds: Int
)

data class StopTimeSequencePoint(
    val stopId: String,
    val lat: Double,
    val lon: Double,
    val arrivalSeconds: Int,
    val departureSeconds: Int,
    val stopSequence: Int
)

data class StaticFeedData(
    val source: FeedSource,
    val routes: Map<String, TransitRoute>,
    val stops: Map<String, TransitStop>,
    val trips: Map<String, TripInfo>,
    val shapes: Map<String, List<LatLngPoint>>,
    /** Maps routeId -> representative shape IDs (up to 2 directions) for fast map polylines. */
    val routeRepresentativeShapes: Map<String, List<String>>,
    /** Active trip IDs mapped to ordered stop times for rail interpolation and route stop lists. */
    val activeTripStops: Map<String, List<StopTimeSequencePoint>>,
    /** Maps stopId -> sorted list of today's scheduled arrivals (for ETA countdowns). */
    val stopArrivals: Map<String, List<ScheduledStopTime>>,
    /** Maps stopId -> set of routeIds serving that stop (populated from stop_times). */
    val stopRouteIds: Map<String, Set<String>>,
    val updatedAtMillis: Long
)

data class VehicleMarker(
    val id: String,
    val source: FeedSource,
    val routeId: String,
    val routeKey: String,
    val routeLabel: String,
    val routeLongName: String,
    val headsign: String,
    val mode: TransitMode,
    val colorHex: Long,
    val lat: Double,
    val lon: Double,
    val bearing: Float?,
    val speedKmh: Float?,
    val vehicleLabel: String,
    val tripId: String,
    val currentStopId: String,
    val currentStopName: String,
    val currentStatus: String,
    val timestampSeconds: Long,
    val isScheduledEstimate: Boolean
)

data class ArrivalEstimate(
    val id: String,
    val routeKey: String,
    val routeLabel: String,
    val headsign: String,
    val mode: TransitMode,
    val colorHex: Long,
    val minutesAway: Int,
    val arrivalClockText: String,
    val isLive: Boolean,
    val distanceMeters: Double? = null,
    val vehicleLabel: String? = null
)

data class NearbyStopItem(
    val stop: TransitStop,
    val distanceMeters: Double,
    val servingRoutes: List<TransitRoute>
)

data class FeedStatus(
    val source: FeedSource,
    val count: Int = 0,
    val lastUpdatedMillis: Long = 0L,
    val isLoading: Boolean = false,
    val isScheduledOnly: Boolean = false,
    val errorMessage: String? = null
)

data class FavoriteRoute(
    val routeKey: String,
    val sourceId: String,
    val routeId: String,
    val displayTitle: String,
    val longName: String,
    val modeName: String,
    val colorHex: Long
)

data class FavoriteStop(
    val stopKey: String,
    val sourceId: String,
    val stopId: String,
    val name: String,
    val code: String,
    val lat: Double,
    val lon: Double,
    val modeName: String
)
