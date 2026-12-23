package my.transit.kltracker.data.repository

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.transit.kltracker.data.model.ArrivalEstimate
import my.transit.kltracker.data.model.FeedSource
import my.transit.kltracker.data.model.LatLngPoint
import my.transit.kltracker.data.model.StaticFeedData
import my.transit.kltracker.data.model.TransitMode
import my.transit.kltracker.data.model.TransitRoute
import my.transit.kltracker.data.model.TransitStop
import my.transit.kltracker.data.model.VehicleMarker
import my.transit.kltracker.data.parser.GtfsRtDecoder
import my.transit.kltracker.data.parser.GtfsStaticParser
import my.transit.kltracker.data.util.TransitUtils
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class TransitRepository(context: Context) {

    private val cacheDir = File(context.filesDir, "gtfs_cache").apply { mkdirs() }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val staticCacheMaxAgeMillis = TimeUnit.HOURS.toMillis(24)

    suspend fun loadStaticFeed(
        source: FeedSource,
        forceRefresh: Boolean = false
    ): Result<StaticFeedData> = withContext(Dispatchers.IO) {
        runCatching {
            val zipFile = File(cacheDir, "${source.id}.zip")
            val age = System.currentTimeMillis() - zipFile.lastModified()
            val needsDownload = forceRefresh || !zipFile.exists() || zipFile.length() == 0L || age > staticCacheMaxAgeMillis

            if (needsDownload) {
                downloadToFile(source.staticUrl, zipFile)
            }

            try {
                GtfsStaticParser.parseZip(source, zipFile)
            } catch (parseError: Exception) {
                // If cached zip is corrupted, retry fresh download once.
                if (!needsDownload) {
                    downloadToFile(source.staticUrl, zipFile)
                    GtfsStaticParser.parseZip(source, zipFile)
                } else {
                    throw parseError
                }
            }
        }
    }

    suspend fun fetchLiveVehicles(
        source: FeedSource,
        staticData: StaticFeedData?
    ): Result<List<VehicleMarker>> = withContext(Dispatchers.IO) {
        val url = source.realtimeUrl ?: return@withContext Result.success(emptyList())
        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "KLTransitLive/1.0 (Android)")
                .header("Accept", "application/x-protobuf, application/octet-stream, */*")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code} for ${source.displayName}")
                }
                val bytes = response.body?.bytes()
                    ?: throw IllegalStateException("Empty GTFS-RT payload for ${source.displayName}")
                val feed = GtfsRtDecoder.decodeFeedMessage(bytes)
                val fallbackTimestamp = feed.timestampSeconds

                feed.vehicles.mapNotNull { dv ->
                    if (!TransitUtils.isValidMalaysiaCoord(dv.lat, dv.lon)) return@mapNotNull null

                    val trip = staticData?.trips?.get(dv.tripId)
                    val resolvedRouteId = dv.routeId.ifBlank { trip?.routeId ?: "" }
                    val route = staticData?.routes?.get(resolvedRouteId)
                    val stop = if (dv.stopId.isNotBlank()) staticData?.stops?.get(dv.stopId) else null

                    val mode = route?.mode ?: when (source) {
                        FeedSource.RAPID_BUS_KL -> TransitMode.RAPID_BUS
                        FeedSource.MRT_FEEDER -> TransitMode.MRT_FEEDER
                        FeedSource.KTMB -> TransitMode.KTM
                        FeedSource.RAPID_RAIL_KL -> TransitMode.LRT
                    }

                    val routeLabel = route?.displayTitle ?: resolvedRouteId.ifBlank { mode.shortLabel }
                    val colorHex = route?.colorHex ?: mode.defaultColorHex
                    val vehicleLabel = dv.vehicleLabel.ifBlank { dv.licensePlate }.ifBlank { dv.vehicleId }.ifBlank { dv.entityId }

                    VehicleMarker(
                        id = "${source.id}:${dv.entityId.ifBlank { vehicleLabel }}",
                        source = source,
                        routeId = resolvedRouteId,
                        routeKey = "${source.id}:$resolvedRouteId",
                        routeLabel = routeLabel,
                        routeLongName = route?.longName.orEmpty(),
                        headsign = trip?.headsign.orEmpty(),
                        mode = mode,
                        colorHex = colorHex,
                        lat = dv.lat,
                        lon = dv.lon,
                        bearing = dv.bearing,
                        speedKmh = dv.speedMs?.let { if (it >= 0f && it < 120f) it * 3.6f else null },
                        vehicleLabel = vehicleLabel,
                        tripId = dv.tripId,
                        currentStopId = dv.stopId,
                        currentStopName = stop?.name.orEmpty(),
                        currentStatus = GtfsRtDecoder.vehicleStatusLabel(dv.currentStatus),
                        timestampSeconds = dv.timestampSeconds.takeIf { it > 0L } ?: fallbackTimestamp,
                        isScheduledEstimate = false
                    )
                }
            }
        }
    }

    /**
     * Generates clearly labeled scheduled train positions for MRT, LRT, and Monorail
     * by interpolating along today's active GTFS static stop times.
     */
    fun computeScheduledRailPositions(
        staticData: StaticFeedData?,
        nowSecondsKL: Int = TransitUtils.currentSecondsSinceMidnightKL()
    ): List<VehicleMarker> {
        if (staticData == null || staticData.source != FeedSource.RAPID_RAIL_KL) return emptyList()

        val result = ArrayList<VehicleMarker>()
        staticData.activeTripStops.forEach { (tripId, stopSeq) ->
            if (stopSeq.size < 2) return@forEach
            val firstDep = stopSeq.first().departureSeconds
            val lastArr = stopSeq.last().arrivalSeconds
            if (nowSecondsKL < firstDep || nowSecondsKL > lastArr) return@forEach

            // Find the current segment containing nowSecondsKL
            var segIndex = -1
            for (i in 0 until stopSeq.size - 1) {
                val a = stopSeq[i]
                val b = stopSeq[i + 1]
                if (nowSecondsKL in a.departureSeconds..b.arrivalSeconds ||
                    nowSecondsKL in a.arrivalSeconds..a.departureSeconds
                ) {
                    segIndex = i
                    break
                }
            }
            if (segIndex < 0) return@forEach

            val a = stopSeq[segIndex]
            val b = stopSeq[segIndex + 1]
            val isStopped = nowSecondsKL <= a.departureSeconds
            val fraction = if (isStopped) {
                0.0
            } else {
                val span = (b.arrivalSeconds - a.departureSeconds).coerceAtLeast(1)
                ((nowSecondsKL - a.departureSeconds).toDouble() / span).coerceIn(0.0, 1.0)
            }

            val lat = a.lat + (b.lat - a.lat) * fraction
            val lon = a.lon + (b.lon - a.lon) * fraction
            if (!TransitUtils.isValidMalaysiaCoord(lat, lon)) return@forEach

            val trip = staticData.trips[tripId] ?: return@forEach
            val route = staticData.routes[trip.routeId] ?: return@forEach
            val targetStop = staticData.stops[if (isStopped) a.stopId else b.stopId]

            val bearing = computeBearing(a.lat, a.lon, b.lat, b.lon)

            result.add(
                VehicleMarker(
                    id = "sched:${staticData.source.id}:$tripId",
                    source = staticData.source,
                    routeId = trip.routeId,
                    routeKey = route.key,
                    routeLabel = route.displayTitle,
                    routeLongName = route.longName,
                    headsign = trip.headsign,
                    mode = route.mode,
                    colorHex = route.colorHex,
                    lat = lat,
                    lon = lon,
                    bearing = bearing,
                    speedKmh = null,
                    vehicleLabel = "Scheduled",
                    tripId = tripId,
                    currentStopId = targetStop?.stopId.orEmpty(),
                    currentStopName = targetStop?.name.orEmpty(),
                    currentStatus = if (isStopped) "Scheduled at" else "Scheduled to",
                    timestampSeconds = System.currentTimeMillis() / 1000L,
                    isScheduledEstimate = true
                )
            )
        }

        // Guard against an overly dense timetable map by capping per-route markers
        return result
            .groupBy { it.routeId }
            .flatMap { (_, list) -> list.take(18) }
    }

    /**
     * Combines nearby live GPS vehicles serving a stop with official static scheduled arrivals.
     */
    fun computeStopArrivals(
        stop: TransitStop,
        staticData: StaticFeedData?,
        liveVehicles: List<VehicleMarker>,
        nowSecondsKL: Int = TransitUtils.currentSecondsSinceMidnightKL()
    ): List<ArrivalEstimate> {
        val estimates = ArrayList<ArrivalEstimate>()

        // 1. Live approaching vehicles serving routes that stop here (or currently targeting this stop)
        val servingRouteIds = staticData?.stopRouteIds?.get(stop.stopId).orEmpty()
        val matchingLive = liveVehicles.filter { v ->
            v.source == stop.source && (v.currentStopId == stop.stopId || servingRouteIds.contains(v.routeId))
        }

        matchingLive.forEach { v ->
            val dist = TransitUtils.haversineMeters(v.lat, v.lon, stop.lat, stop.lon)
            if (v.currentStopId == stop.stopId || dist <= 4500.0) {
                val speedMs = ((v.speedKmh ?: 24f).coerceAtLeast(10f)) / 3.6
                val etaSeconds = (dist / speedMs).toInt()
                val minutesAway = (etaSeconds / 60).coerceAtLeast(0)
                if (minutesAway <= 30) {
                    estimates.add(
                        ArrivalEstimate(
                            id = "live:${v.id}",
                            routeKey = v.routeKey,
                            routeLabel = v.routeLabel,
                            headsign = v.headsign.ifBlank { v.routeLongName },
                            mode = v.mode,
                            colorHex = v.colorHex,
                            minutesAway = minutesAway,
                            arrivalClockText = TransitUtils.formatSecondsAsClock(nowSecondsKL + etaSeconds),
                            isLive = true,
                            distanceMeters = dist,
                            vehicleLabel = v.vehicleLabel
                        )
                    )
                }
            }
        }

        // 2. Scheduled arrivals from GTFS static stop_times (especially essential for MRT/LRT/Monorail & fallback for buses)
        val scheduled = staticData?.stopArrivals?.get(stop.stopId).orEmpty()
        val perRouteCount = HashMap<String, Int>()
        scheduled.forEach { st ->
            val adjustedArr = if (nowSecondsKL > 75600 && st.arrivalSeconds < 14400) {
                st.arrivalSeconds + 86400
            } else {
                st.arrivalSeconds
            }
            val delta = adjustedArr - nowSecondsKL
            if (delta < -30 || delta > 7200) return@forEach

            val countSoFar = perRouteCount[st.routeId] ?: 0
            if (countSoFar >= 3) return@forEach
            perRouteCount[st.routeId] = countSoFar + 1

            val route = staticData?.routes?.get(st.routeId) ?: return@forEach
            val trip = staticData.trips[st.tripId]
            val minutes = (delta / 60).coerceAtLeast(0)

            estimates.add(
                ArrivalEstimate(
                    id = "sched:${st.tripId}:${st.stopSequence}",
                    routeKey = route.key,
                    routeLabel = route.displayTitle,
                    headsign = trip?.headsign.orEmpty().ifBlank { route.longName },
                    mode = route.mode,
                    colorHex = route.colorHex,
                    minutesAway = minutes,
                    arrivalClockText = TransitUtils.formatSecondsAsClock(st.arrivalSeconds),
                    isLive = false
                )
            )
        }

        return estimates
            .sortedWith(compareBy<ArrivalEstimate> { !it.isLive }.thenBy { it.minutesAway })
            .take(24)
    }

    fun getRoutePolylines(
        staticData: StaticFeedData?,
        routeId: String
    ): List<List<LatLngPoint>> {
        if (staticData == null) return emptyList()
        val shapeIds = staticData.routeRepresentativeShapes[routeId].orEmpty()
        return shapeIds.mapNotNull { staticData.shapes[it] }.filter { it.size >= 2 }
    }

    fun getRoutesForStop(
        staticData: StaticFeedData?,
        stopId: String
    ): List<TransitRoute> {
        if (staticData == null) return emptyList()
        return staticData.stopRouteIds[stopId]
            .orEmpty()
            .mapNotNull { staticData.routes[it] }
            .sortedBy { it.displayTitle }
    }

    private fun downloadToFile(url: String, target: File) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "KLTransitLive/1.0 (Android)")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} downloading $url")
            }
            val body = response.body ?: throw IllegalStateException("Empty body from $url")
            val temp = File(target.parentFile, "${target.name}.tmp")
            temp.outputStream().use { out ->
                body.byteStream().copyTo(out)
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        }
    }

    private fun computeBearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)
        val y = sin(dLon) * cos(rLat2)
        val x = cos(rLat1) * sin(rLat2) - sin(rLat1) * cos(rLat2) * cos(dLon)
        return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
    }
}
