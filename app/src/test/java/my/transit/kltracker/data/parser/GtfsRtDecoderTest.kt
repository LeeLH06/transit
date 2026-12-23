package my.transit.kltracker.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

class GtfsRtDecoderTest {

    @Test
    fun decodesFeedMessageWithVehiclePosition() {
        val header = encodeMessage {
            writeString(1, "2.0")
            writeVarint(2, 0L)
            writeVarint(3, 1735000000L)
        }

        val trip = encodeMessage {
            writeString(1, "trip_42")
            writeString(5, "U80")
            writeVarint(6, 1L)
        }

        val position = encodeMessage {
            writeFloat(1, 3.1342f)
            writeFloat(2, 101.6861f)
            writeFloat(3, 180.0f)
            writeFloat(5, 10.0f)
        }

        val vehicleDesc = encodeMessage {
            writeString(1, "BUS_1001")
            writeString(2, "WA1234B")
        }

        val vehiclePos = encodeMessage {
            writeBytes(1, trip)
            writeBytes(2, position)
            writeVarint(4, 2L) // IN_TRANSIT_TO
            writeVarint(5, 1735000005L)
            writeString(7, "KL108")
            writeBytes(8, vehicleDesc)
        }

        val entity = encodeMessage {
            writeString(1, "ent-1")
            writeBytes(4, vehiclePos)
        }

        val deletedEntity = encodeMessage {
            writeString(1, "ent-deleted")
            writeVarint(2, 1L)
            writeBytes(4, vehiclePos)
        }

        val feedBytes = encodeMessage {
            writeBytes(1, header)
            writeBytes(2, entity)
            writeBytes(2, deletedEntity)
        }

        val decoded = GtfsRtDecoder.decodeFeedMessage(feedBytes)
        assertEquals(1735000000L, decoded.timestampSeconds)
        assertEquals(1, decoded.vehicles.size)

        val v = decoded.vehicles.first()
        assertEquals("ent-1", v.entityId)
        assertEquals("trip_42", v.tripId)
        assertEquals("U80", v.routeId)
        assertEquals(1, v.directionId)
        assertEquals(3.1342, v.lat, 0.0005)
        assertEquals(101.6861, v.lon, 0.0005)
        assertNotNull(v.bearing)
        assertEquals(180.0f, v.bearing!!, 0.01f)
        assertNotNull(v.speedMs)
        assertEquals(10.0f, v.speedMs!!, 0.01f)
        assertEquals("KL108", v.stopId)
        assertEquals("WA1234B", v.vehicleLabel)
        assertEquals(1735000005L, v.timestampSeconds)
    }

    private fun encodeMessage(block: ProtoWriter.() -> Unit): ByteArray {
        val out = ByteArrayOutputStream()
        ProtoWriter(out).block()
        return out.toByteArray()
    }

    private class ProtoWriter(private val out: ByteArrayOutputStream) {
        fun writeVarint(fieldNumber: Int, value: Long) {
            writeRawVarint(((fieldNumber shl 3) or 0).toLong())
            writeRawVarint(value)
        }

        fun writeBytes(fieldNumber: Int, data: ByteArray) {
            writeRawVarint(((fieldNumber shl 3) or 2).toLong())
            writeRawVarint(data.size.toLong())
            out.write(data)
        }

        fun writeString(fieldNumber: Int, value: String) {
            writeBytes(fieldNumber, value.toByteArray(StandardCharsets.UTF_8))
        }

        fun writeFloat(fieldNumber: Int, value: Float) {
            writeRawVarint(((fieldNumber shl 3) or 5).toLong())
            val buf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(value)
            out.write(buf.array())
        }

        private fun writeRawVarint(input: Long) {
            var v = input
            while (true) {
                if ((v and 0x7FL.inv()) == 0L) {
                    out.write(v.toInt())
                    return
                }
                out.write(((v.toInt() and 0x7F) or 0x80))
                v = v ushr 7
            }
        }
    }
}
