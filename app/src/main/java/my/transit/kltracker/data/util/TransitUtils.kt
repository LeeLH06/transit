package my.transit.kltracker.data.util

import my.transit.kltracker.data.model.FeedSource
import my.transit.kltracker.data.model.TransitMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object TransitUtils {
    val KL_TIME_ZONE: TimeZone = TimeZone.getTimeZone("Asia/Kuala_Lumpur")

    // Default fallback center: KL Sentral
    const val KL_SENTRAL_LAT = 3.1342
    const val KL_SENTRAL_LON = 101.6861

    fun todayDateCompact(): String {
        val cal = Calendar.getInstance(KL_TIME_ZONE)
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d%02d%02d", y, m, d)
    }

    /** Returns Calendar.MONDAY..Calendar.SUNDAY for current day in Malaysia time. */
    fun todayDayOfWeek(): Int = Calendar.getInstance(KL_TIME_ZONE).get(Calendar.DAY_OF_WEEK)

    fun currentSecondsSinceMidnightKL(): Int {
        val cal = Calendar.getInstance(KL_TIME_ZONE)
        return cal.get(Calendar.HOUR_OF_DAY) * 3600 +
            cal.get(Calendar.MINUTE) * 60 +
            cal.get(Calendar.SECOND)
    }

    fun formatSecondsAsClock(totalSeconds: Int): String {
        val normalized = ((totalSeconds % 86400) + 86400) % 86400
        val h = normalized / 3600
        val m = (normalized % 3600) / 60
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    fun formatMillisAsClock(millis: Long): String {
        if (millis <= 0L) return "—"
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
        fmt.timeZone = KL_TIME_ZONE
        return fmt.format(millis)
    }

    /** Parses GTFS time string HH:MM:SS (supports hours >= 24). Returns null if malformed. */
    fun parseGtfsTimeSeconds(raw: String): Int? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split(':')
        if (parts.size < 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val s = if (parts.size >= 3) parts[2].toIntOrNull() ?: 0 else 0
        return h * 3600 + m * 60 + s
    }

    fun parseColorHex(raw: String?, fallback: Long): Long {
        if (raw.isNullOrBlank()) return fallback
        val clean = raw.trim().removePrefix("#")
        if (clean.length != 6) return fallback
        val parsed = clean.toLongOrNull(16) ?: return fallback
        return 0xFF000000L or parsed
    }

    fun resolveMode(
        source: FeedSource,
        routeId: String,
        shortName: String,
        longName: String,
        gtfsRouteType: Int?
    ): TransitMode {
        return when (source) {
            FeedSource.RAPID_BUS_KL -> TransitMode.RAPID_BUS
            FeedSource.MRT_FEEDER -> TransitMode.MRT_FEEDER
            FeedSource.KTMB -> TransitMode.KTM
            FeedSource.RAPID_RAIL_KL -> {
                val combined = "$routeId $shortName $longName".uppercase(Locale.US)
                when {
                    combined.contains("MONORAIL") || combined.contains("MRL") ||
                        shortName.equals("MR", ignoreCase = true) ||
                        routeId.equals("MR", ignoreCase = true) -> TransitMode.MONORAIL
                    combined.contains("MRT") || combined.contains("KAJANG") ||
                        combined.contains("PUTRAJAYA") || combined.contains("KGL") ||
                        combined.contains("SBK") || combined.contains("PYL") -> TransitMode.MRT
                    combined.contains("BRT") || gtfsRouteType == 3 -> TransitMode.RAPID_BUS
                    else -> TransitMode.LRT
                }
            }
        }
    }

    fun resolveDefaultColor(mode: TransitMode, routeId: String, shortName: String, longName: String): Long {
        val combined = "$routeId $shortName $longName".uppercase(Locale.US)
        return when {
            combined.contains("PUTRAJAYA") || combined.contains("PYL") -> 0xFFD9A400L
            combined.contains("KAJANG") || combined.contains("KGL") || combined.contains("SBK") -> 0xFF107C41L
            combined.contains("KELANA JAYA") || routeId.equals("KJ", true) || shortName.equals("KJ", true) -> 0xFFE03A3EL
            combined.contains("SRI PETALING") || routeId.equals("SP", true) || shortName.equals("SP", true) -> 0xFF7B2D3DL
            combined.contains("AMPANG") || routeId.equals("AG", true) || shortName.equals("AG", true) -> 0xFFF38B00L
            combined.contains("MONORAIL") || routeId.equals("MR", true) || shortName.equals("MR", true) -> 0xFF76B800L
            else -> mode.defaultColorHex
        }
    }

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2).pow(2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    fun formatDistance(meters: Double): String {
        return if (meters < 1000) {
            "${meters.toInt()} m"
        } else {
            String.format(Locale.US, "%.1f km", meters / 1000.0)
        }
    }

    fun isValidMalaysiaCoord(lat: Double, lon: Double): Boolean {
        return lat in 0.8..7.5 && lon in 99.5..119.5
    }
}
