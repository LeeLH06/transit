package my.transit.kltracker.data.parser

import my.transit.kltracker.data.model.FeedSource
import my.transit.kltracker.data.model.LatLngPoint
import my.transit.kltracker.data.model.ScheduledStopTime
import my.transit.kltracker.data.model.StaticFeedData
import my.transit.kltracker.data.model.StopTimeSequencePoint
import my.transit.kltracker.data.model.TransitMode
import my.transit.kltracker.data.model.TransitRoute
import my.transit.kltracker.data.model.TransitStop
import my.transit.kltracker.data.model.TripInfo
import my.transit.kltracker.data.util.TransitUtils
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.Calendar
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

object GtfsStaticParser {

    fun parseZip(
        source: FeedSource,
        zipFile: File,
        nowSecondsKL: Int = TransitUtils.currentSecondsSinceMidnightKL(),
        todayCompact: String = TransitUtils.todayDateCompact(),
        dayOfWeek: Int = TransitUtils.todayDayOfWeek()
    ): StaticFeedData {
        ZipFile(zipFile).use { zip ->
            val routes = parseRoutes(zip, source)
            val defaultMode = when (source) {
                FeedSource.RAPID_BUS_KL -> TransitMode.RAPID_BUS
                FeedSource.MRT_FEEDER -> TransitMode.MRT_FEEDER
                FeedSource.KTMB -> TransitMode.KTM
                FeedSource.RAPID_RAIL_KL -> TransitMode.LRT
            }
            val stops = parseStops(zip, source, defaultMode)
            val activeServiceIds = parseActiveServiceIds(zip, todayCompact, dayOfWeek)
            val trips = parseTrips(zip)

            // Choose up to 2 representative shapes per route (preferring direction 0 and 1)
            val routeRepresentativeShapes = HashMap<String, MutableList<String>>()
            val shapeDirsSeen = HashMap<String, MutableSet<Int>>()
            val activeTripIds = HashSet<String>()

            trips.values.forEach { trip ->
                val isActive = activeServiceIds.isEmpty() || activeServiceIds.contains(trip.serviceId)
                if (isActive) {
                    activeTripIds.add(trip.tripId)
                }
                if (trip.shapeId.isNotBlank()) {
                    val dirs = shapeDirsSeen.getOrPut(trip.routeId) { HashSet() }
                    val list = routeRepresentativeShapes.getOrPut(trip.routeId) { ArrayList(2) }
                    if (list.size < 2 && !list.contains(trip.shapeId) && (dirs.add(trip.directionId) || list.isEmpty())) {
                        list.add(trip.shapeId)
                    }
                }
            }

            val neededShapeIds = HashSet<String>()
            routeRepresentativeShapes.values.forEach { neededShapeIds.addAll(it) }
            val maxPoints = if (source == FeedSource.RAPID_RAIL_KL) 450 else 200
            val shapes = parseShapes(zip, neededShapeIds, maxPoints)

            // Parse stop_times: keep compact rolling window for arrivals, full active trip stops for rail interpolation.
            val keepFullTripStops = (source == FeedSource.RAPID_RAIL_KL)
            val windowStart = nowSecondsKL - 300 // 5 min ago
            val windowEnd = nowSecondsKL + 10800 // next 3 hours

            val stopArrivalsMut = HashMap<String, MutableList<ScheduledStopTime>>()
            val stopRouteIdsMut = HashMap<String, MutableSet<String>>()
            val activeTripStopsMut = HashMap<String, MutableList<StopTimeSequencePoint>>()

            forEachCsvRow(zip, "stop_times.txt") { header, cols ->
                val tripId = CsvParser.get(cols, header, "trip_id")
                val stopId = CsvParser.get(cols, header, "stop_id")
                if (tripId.isEmpty() || stopId.isEmpty()) return@forEachCsvRow
                val trip = trips[tripId] ?: return@forEachCsvRow

                // Always track which routes serve each stop
                stopRouteIdsMut.getOrPut(stopId) { HashSet(4) }.add(trip.routeId)

                if (!activeTripIds.contains(tripId)) return@forEachCsvRow

                val arrSec = TransitUtils.parseGtfsTimeSeconds(CsvParser.get(cols, header, "arrival_time"))
                    ?: return@forEachCsvRow
                val depSec = TransitUtils.parseGtfsTimeSeconds(CsvParser.get(cols, header, "departure_time"))
                    ?: arrSec
                val seq = CsvParser.get(cols, header, "stop_sequence").toIntOrNull() ?: 0

                if (keepFullTripStops) {
                    val stop = stops[stopId]
                    if (stop != null) {
                        activeTripStopsMut.getOrPut(tripId) { ArrayList() }.add(
                            StopTimeSequencePoint(
                                stopId = stopId,
                                lat = stop.lat,
                                lon = stop.lon,
                                arrivalSeconds = arrSec,
                                departureSeconds = depSec,
                                stopSequence = seq
                            )
                        )
                    }
                }

                // Store upcoming arrival window (also handle after-midnight wrap)
                val inWindow = arrSec in windowStart..windowEnd ||
                    (nowSecondsKL > 75600 && (arrSec + 86400) in windowStart..windowEnd)
                if (inWindow) {
                    stopArrivalsMut.getOrPut(stopId) { ArrayList() }.add(
                        ScheduledStopTime(
                            tripId = tripId,
                            routeId = trip.routeId,
                            stopId = stopId,
                            stopSequence = seq,
                            arrivalSeconds = arrSec,
                            departureSeconds = depSec
                        )
                    )
                }
            }

            // Sort arrival lists and trip sequences
            stopArrivalsMut.values.forEach { list -> list.sortBy { it.arrivalSeconds } }
            activeTripStopsMut.values.forEach { list -> list.sortBy { it.stopSequence } }

            // Refine stop mode for Rapid Rail stops using their serving routes
            val refinedStops = if (source == FeedSource.RAPID_RAIL_KL) {
                stops.mapValues { (stopId, stop) ->
                    val routeIds = stopRouteIdsMut[stopId]
                    val inferredMode = routeIds?.firstNotNullOfOrNull { routes[it]?.mode } ?: stop.mode
                    stop.copy(mode = inferredMode)
                }
            } else {
                stops
            }

            return StaticFeedData(
                source = source,
                routes = routes,
                stops = refinedStops,
                trips = trips,
                shapes = shapes,
                routeRepresentativeShapes = routeRepresentativeShapes,
                activeTripStops = activeTripStopsMut,
                stopArrivals = stopArrivalsMut,
                stopRouteIds = stopRouteIdsMut,
                updatedAtMillis = zipFile.lastModified().takeIf { it > 0 } ?: System.currentTimeMillis()
            )
        }
    }

    private fun parseRoutes(zip: ZipFile, source: FeedSource): Map<String, TransitRoute> {
        val result = LinkedHashMap<String, TransitRoute>()
        forEachCsvRow(zip, "routes.txt") { header, cols ->
            val routeId = CsvParser.get(cols, header, "route_id")
            if (routeId.isEmpty()) return@forEachCsvRow
            val shortName = CsvParser.get(cols, header, "route_short_name")
            val longName = CsvParser.get(cols, header, "route_long_name")
            val typeInt = CsvParser.get(cols, header, "route_type").toIntOrNull()
            val mode = TransitUtils.resolveMode(source, routeId, shortName, longName, typeInt)
            val fallbackColor = TransitUtils.resolveDefaultColor(mode, routeId, shortName, longName)
            val colorHex = TransitUtils.parseColorHex(CsvParser.get(cols, header, "route_color"), fallbackColor)
            val key = "${source.id}:$routeId"
            result[routeId] = TransitRoute(
                key = key,
                source = source,
                routeId = routeId,
                shortName = shortName,
                longName = longName,
                mode = mode,
                colorHex = colorHex
            )
        }
        return result
    }

    private fun parseStops(
        zip: ZipFile,
        source: FeedSource,
        defaultMode: TransitMode
    ): Map<String, TransitStop> {
        val result = LinkedHashMap<String, TransitStop>()
        forEachCsvRow(zip, "stops.txt") { header, cols ->
            val stopId = CsvParser.get(cols, header, "stop_id")
            val name = CsvParser.get(cols, header, "stop_name")
            val lat = CsvParser.get(cols, header, "stop_lat").toDoubleOrNull()
            val lon = CsvParser.get(cols, header, "stop_lon").toDoubleOrNull()
            if (stopId.isEmpty() || name.isEmpty() || lat == null || lon == null) return@forEachCsvRow
            if (!TransitUtils.isValidMalaysiaCoord(lat, lon)) return@forEachCsvRow
            val code = CsvParser.get(cols, header, "stop_code")
            result[stopId] = TransitStop(
                key = "${source.id}:$stopId",
                source = source,
                stopId = stopId,
                name = name,
                code = code,
                lat = lat,
                lon = lon,
                mode = defaultMode
            )
        }
        return result
    }

    private fun parseActiveServiceIds(
        zip: ZipFile,
        todayCompact: String,
        dayOfWeek: Int
    ): Set<String> {
        val active = HashSet<String>()
        val dayColumn = when (dayOfWeek) {
            Calendar.MONDAY -> "monday"
            Calendar.TUESDAY -> "tuesday"
            Calendar.WEDNESDAY -> "wednesday"
            Calendar.THURSDAY -> "thursday"
            Calendar.FRIDAY -> "friday"
            Calendar.SATURDAY -> "saturday"
            else -> "sunday"
        }

        forEachCsvRow(zip, "calendar.txt") { header, cols ->
            val serviceId = CsvParser.get(cols, header, "service_id")
            val startDate = CsvParser.get(cols, header, "start_date")
            val endDate = CsvParser.get(cols, header, "end_date")
            val runsToday = CsvParser.get(cols, header, dayColumn) == "1"
            if (serviceId.isNotEmpty() && runsToday && todayCompact >= startDate && todayCompact <= endDate) {
                active.add(serviceId)
            }
        }

        forEachCsvRow(zip, "calendar_dates.txt") { header, cols ->
            val date = CsvParser.get(cols, header, "date")
            if (date != todayCompact) return@forEachCsvRow
            val serviceId = CsvParser.get(cols, header, "service_id")
            val exceptionType = CsvParser.get(cols, header, "exception_type")
            if (serviceId.isEmpty()) return@forEachCsvRow
            when (exceptionType) {
                "1" -> active.add(serviceId)
                "2" -> active.remove(serviceId)
            }
        }

        return active
    }

    private fun parseTrips(zip: ZipFile): Map<String, TripInfo> {
        val result = HashMap<String, TripInfo>()
        forEachCsvRow(zip, "trips.txt") { header, cols ->
            val tripId = CsvParser.get(cols, header, "trip_id")
            val routeId = CsvParser.get(cols, header, "route_id")
            if (tripId.isEmpty() || routeId.isEmpty()) return@forEachCsvRow
            result[tripId] = TripInfo(
                tripId = tripId,
                routeId = routeId,
                serviceId = CsvParser.get(cols, header, "service_id"),
                headsign = CsvParser.get(cols, header, "trip_headsign"),
                shapeId = CsvParser.get(cols, header, "shape_id"),
                directionId = CsvParser.get(cols, header, "direction_id").toIntOrNull() ?: 0
            )
        }
        return result
    }

    private fun parseShapes(
        zip: ZipFile,
        neededShapeIds: Set<String>,
        maxPointsPerShape: Int
    ): Map<String, List<LatLngPoint>> {
        if (neededShapeIds.isEmpty()) return emptyMap()
        val raw = HashMap<String, MutableList<Pair<Int, LatLngPoint>>>()
        forEachCsvRow(zip, "shapes.txt") { header, cols ->
            val shapeId = CsvParser.get(cols, header, "shape_id")
            if (!neededShapeIds.contains(shapeId)) return@forEachCsvRow
            val lat = CsvParser.get(cols, header, "shape_pt_lat").toDoubleOrNull() ?: return@forEachCsvRow
            val lon = CsvParser.get(cols, header, "shape_pt_lon").toDoubleOrNull() ?: return@forEachCsvRow
            val seq = CsvParser.get(cols, header, "shape_pt_sequence").toIntOrNull() ?: 0
            raw.getOrPut(shapeId) { ArrayList() }.add(seq to LatLngPoint(lat, lon))
        }

        return raw.mapValues { (_, points) ->
            points.sortBy { it.first }
            val coords = points.map { it.second }
            if (coords.size <= maxPointsPerShape) {
                coords
            } else {
                val step = (coords.size - 1).toDouble() / (maxPointsPerShape - 1)
                List(maxPointsPerShape) { idx ->
                    coords[(idx * step).toInt().coerceIn(0, coords.lastIndex)]
                }
            }
        }
    }

    private fun findEntry(zip: ZipFile, targetName: String): ZipEntry? {
        zip.getEntry(targetName)?.let { return it }
        val entries = zip.entries()
        while (entries.hasMoreElements()) {
            val e = entries.nextElement()
            if (!e.isDirectory && e.name.endsWith("/$targetName", ignoreCase = true)) {
                return e
            }
            if (!e.isDirectory && e.name.equals(targetName, ignoreCase = true)) {
                return e
            }
        }
        return null
    }

    private fun forEachCsvRow(
        zip: ZipFile,
        fileName: String,
        onRow: (header: Map<String, Int>, cols: List<String>) -> Unit
    ) {
        val entry = findEntry(zip, fileName) ?: return
        BufferedReader(InputStreamReader(zip.getInputStream(entry), StandardCharsets.UTF_8), 16 * 1024).use { br ->
            val headerLine = br.readLine() ?: return
            val header = CsvParser.parseHeader(headerLine)
            while (true) {
                val line = br.readLine() ?: break
                if (line.isBlank()) continue
                val cols = CsvParser.parseLine(line)
                onRow(header, cols)
            }
        }
    }
}
