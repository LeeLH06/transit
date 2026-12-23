package my.transit.kltracker.data.parser

import java.nio.charset.StandardCharsets

/**
 * Lightweight, zero-dependency Protobuf wire-format decoder for GTFS-Realtime FeedMessage.
 * Field numbers follow the official gtfs-realtime.proto specification.
 */
object GtfsRtDecoder {

    data class DecodedFeed(
        val timestampSeconds: Long,
        val vehicles: List<DecodedVehicle>
    )

    data class DecodedVehicle(
        val entityId: String,
        val tripId: String,
        val routeId: String,
        val directionId: Int,
        val lat: Double,
        val lon: Double,
        val bearing: Float?,
        val speedMs: Float?,
        val timestampSeconds: Long,
        val stopId: String,
        val currentStatus: Int,
        val vehicleId: String,
        val vehicleLabel: String,
        val licensePlate: String
    )

    fun decodeFeedMessage(bytes: ByteArray): DecodedFeed {
        val reader = ProtoReader(bytes, 0, bytes.size)
        var headerTimestamp = 0L
        val vehicles = ArrayList<DecodedVehicle>(128)

        while (reader.hasRemaining()) {
            val tag = reader.readVarint() ?: break
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()

            when (fieldNumber) {
                1 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    val sub = reader.readSubReader() ?: break
                    headerTimestamp = decodeFeedHeaderTimestamp(sub)
                } else {
                    reader.skipField(wireType)
                }

                2 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    val sub = reader.readSubReader() ?: break
                    val decoded = decodeFeedEntity(sub)
                    if (decoded != null) {
                        vehicles.add(decoded)
                    }
                } else {
                    reader.skipField(wireType)
                }

                else -> reader.skipField(wireType)
            }
        }

        return DecodedFeed(timestampSeconds = headerTimestamp, vehicles = vehicles)
    }

    private fun decodeFeedHeaderTimestamp(reader: ProtoReader): Long {
        var ts = 0L
        while (reader.hasRemaining()) {
            val tag = reader.readVarint() ?: break
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when (fieldNumber) {
                3 -> if (wireType == WIRE_VARINT) ts = reader.readVarint() ?: 0L else reader.skipField(wireType)
                else -> reader.skipField(wireType)
            }
        }
        return ts
    }

    private fun decodeFeedEntity(reader: ProtoReader): DecodedVehicle? {
        var entityId = ""
        var isDeleted = false
        var vehicleSub: ByteRange? = null

        while (reader.hasRemaining()) {
            val tag = reader.readVarint() ?: break
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()
            when (fieldNumber) {
                1 -> if (wireType == WIRE_LENGTH_DELIMITED) entityId = reader.readString() else reader.skipField(wireType)
                2 -> if (wireType == WIRE_VARINT) isDeleted = (reader.readVarint() ?: 0L) != 0L else reader.skipField(wireType)
                4 -> if (wireType == WIRE_LENGTH_DELIMITED) vehicleSub = reader.readBytesRange() else reader.skipField(wireType)
                else -> reader.skipField(wireType)
            }
        }

        if (isDeleted || vehicleSub == null) return null
        return decodeVehiclePosition(reader.bytes, vehicleSub.start, vehicleSub.end, entityId)
    }

    private fun decodeVehiclePosition(
        bytes: ByteArray,
        start: Int,
        end: Int,
        entityId: String
    ): DecodedVehicle? {
        val reader = ProtoReader(bytes, start, end)
        var tripId = ""
        var routeId = ""
        var directionId = 0
        var lat = Double.NaN
        var lon = Double.NaN
        var bearing: Float? = null
        var speedMs: Float? = null
        var currentStatus = 2 // IN_TRANSIT_TO default per GTFS-RT spec
        var timestamp = 0L
        var stopId = ""
        var vehicleId = ""
        var vehicleLabel = ""
        var licensePlate = ""

        while (reader.hasRemaining()) {
            val tag = reader.readVarint() ?: break
            val fieldNumber = (tag ushr 3).toInt()
            val wireType = (tag and 0x07L).toInt()

            when (fieldNumber) {
                1 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    val sub = reader.readSubReader() ?: break
                    while (sub.hasRemaining()) {
                        val t = sub.readVarint() ?: break
                        val f = (t ushr 3).toInt()
                        val w = (t and 0x07L).toInt()
                        when (f) {
                            1 -> if (w == WIRE_LENGTH_DELIMITED) tripId = sub.readString() else sub.skipField(w)
                            5 -> if (w == WIRE_LENGTH_DELIMITED) routeId = sub.readString() else sub.skipField(w)
                            6 -> if (w == WIRE_VARINT) directionId = (sub.readVarint() ?: 0L).toInt() else sub.skipField(w)
                            else -> sub.skipField(w)
                        }
                    }
                } else {
                    reader.skipField(wireType)
                }

                2 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    val sub = reader.readSubReader() ?: break
                    while (sub.hasRemaining()) {
                        val t = sub.readVarint() ?: break
                        val f = (t ushr 3).toInt()
                        val w = (t and 0x07L).toInt()
                        when (f) {
                            1 -> if (w == WIRE_FIXED32) lat = sub.readFloat().toDouble() else sub.skipField(w)
                            2 -> if (w == WIRE_FIXED32) lon = sub.readFloat().toDouble() else sub.skipField(w)
                            3 -> if (w == WIRE_FIXED32) bearing = sub.readFloat() else sub.skipField(w)
                            5 -> if (w == WIRE_FIXED32) speedMs = sub.readFloat() else sub.skipField(w)
                            else -> sub.skipField(w)
                        }
                    }
                } else {
                    reader.skipField(wireType)
                }

                4 -> if (wireType == WIRE_VARINT) currentStatus = (reader.readVarint() ?: 2L).toInt() else reader.skipField(wireType)
                5 -> if (wireType == WIRE_VARINT) timestamp = reader.readVarint() ?: 0L else reader.skipField(wireType)
                7 -> if (wireType == WIRE_LENGTH_DELIMITED) stopId = reader.readString() else reader.skipField(wireType)

                8 -> if (wireType == WIRE_LENGTH_DELIMITED) {
                    val sub = reader.readSubReader() ?: break
                    while (sub.hasRemaining()) {
                        val t = sub.readVarint() ?: break
                        val f = (t ushr 3).toInt()
                        val w = (t and 0x07L).toInt()
                        when (f) {
                            1 -> if (w == WIRE_LENGTH_DELIMITED) vehicleId = sub.readString() else sub.skipField(w)
                            2 -> if (w == WIRE_LENGTH_DELIMITED) vehicleLabel = sub.readString() else sub.skipField(w)
                            3 -> if (w == WIRE_LENGTH_DELIMITED) licensePlate = sub.readString() else sub.skipField(w)
                            else -> sub.skipField(w)
                        }
                    }
                } else {
                    reader.skipField(wireType)
                }

                else -> reader.skipField(wireType)
            }
        }

        if (lat.isNaN() || lon.isNaN()) return null

        return DecodedVehicle(
            entityId = entityId,
            tripId = tripId,
            routeId = routeId,
            directionId = directionId,
            lat = lat,
            lon = lon,
            bearing = bearing,
            speedMs = speedMs,
            timestampSeconds = timestamp,
            stopId = stopId,
            currentStatus = currentStatus,
            vehicleId = vehicleId,
            vehicleLabel = vehicleLabel,
            licensePlate = licensePlate
        )
    }

    fun vehicleStatusLabel(status: Int): String = when (status) {
        0 -> "Incoming at stop"
        1 -> "Stopped at"
        2 -> "In transit to"
        else -> "In transit"
    }

    private const val WIRE_VARINT = 0
    private const val WIRE_FIXED64 = 1
    private const val WIRE_LENGTH_DELIMITED = 2
    private const val WIRE_FIXED32 = 5

    private data class ByteRange(val start: Int, val end: Int)

    private class ProtoReader(
        val bytes: ByteArray,
        private var pos: Int,
        private val end: Int
    ) {
        fun hasRemaining(): Boolean = pos < end

        fun readVarint(): Long? {
            var result = 0L
            var shift = 0
            while (shift < 64 && pos < end) {
                val b = bytes[pos++].toInt() and 0xFF
                result = result or ((b and 0x7F).toLong() shl shift)
                if ((b and 0x80) == 0) return result
                shift += 7
            }
            return null
        }

        fun readFixed32(): Int {
            if (pos + 4 > end) {
                pos = end
                return 0
            }
            val b0 = bytes[pos].toInt() and 0xFF
            val b1 = bytes[pos + 1].toInt() and 0xFF
            val b2 = bytes[pos + 2].toInt() and 0xFF
            val b3 = bytes[pos + 3].toInt() and 0xFF
            pos += 4
            return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
        }

        fun readFloat(): Float = java.lang.Float.intBitsToFloat(readFixed32())

        fun readBytesRange(): ByteRange? {
            val lengthLong = readVarint() ?: return null
            if (lengthLong < 0L) return null
            val length = lengthLong.toInt()
            val start = pos
            val target = (pos + length).coerceAtMost(end)
            pos = target
            return ByteRange(start, target)
        }

        fun readSubReader(): ProtoReader? {
            val range = readBytesRange() ?: return null
            return ProtoReader(bytes, range.start, range.end)
        }

        fun readString(): String {
            val range = readBytesRange() ?: return ""
            return String(bytes, range.start, range.end - range.start, StandardCharsets.UTF_8)
        }

        fun skipField(wireType: Int) {
            when (wireType) {
                WIRE_VARINT -> readVarint()
                WIRE_FIXED64 -> pos = (pos + 8).coerceAtMost(end)
                WIRE_LENGTH_DELIMITED -> readBytesRange()
                WIRE_FIXED32 -> pos = (pos + 4).coerceAtMost(end)
                else -> pos = end // Unsupported deprecated wire type (e.g. groups)
            }
        }
    }
}
