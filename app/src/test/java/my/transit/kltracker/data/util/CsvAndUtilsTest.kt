package my.transit.kltracker.data.util

import my.transit.kltracker.data.model.FeedSource
import my.transit.kltracker.data.model.TransitMode
import my.transit.kltracker.data.parser.CsvParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CsvAndUtilsTest {

    @Test
    fun parsesQuotedCsvWithBom() {
        val header = CsvParser.parseHeader("\uFEFFstop_id,stop_name,stop_lat,stop_lon")
        val cols = CsvParser.parseLine("KJ15,\"KL Sentral, \"\"Main\"\" Hub\",3.1342,101.6861")
        assertEquals("KJ15", CsvParser.get(cols, header, "stop_id"))
        assertEquals("KL Sentral, \"Main\" Hub", CsvParser.get(cols, header, "stop_name"))
    }

    @Test
    fun parsesGtfsExtendedHoursTime() {
        assertEquals(87300, TransitUtils.parseGtfsTimeSeconds("24:15:00"))
        assertEquals("00:15", TransitUtils.formatSecondsAsClock(87300))
    }

    @Test
    fun resolvesRapidRailModesAndColors() {
        val kglMode = TransitUtils.resolveMode(FeedSource.RAPID_RAIL_KL, "KGL", "KGL", "MRT Kajang Line", 1)
        val pylMode = TransitUtils.resolveMode(FeedSource.RAPID_RAIL_KL, "PYL", "PYL", "MRT Putrajaya Line", 1)
        val mrMode = TransitUtils.resolveMode(FeedSource.RAPID_RAIL_KL, "MR", "MR", "KL Monorail", 1)
        val kjMode = TransitUtils.resolveMode(FeedSource.RAPID_RAIL_KL, "KJ", "KJ", "LRT Kelana Jaya Line", 1)

        assertEquals(TransitMode.MRT, kglMode)
        assertEquals(TransitMode.MRT, pylMode)
        assertEquals(TransitMode.MONORAIL, mrMode)
        assertEquals(TransitMode.LRT, kjMode)
    }

    @Test
    fun validatesDistanceBetweenKlSentralAndKlcc() {
        val dist = TransitUtils.haversineMeters(3.1342, 101.6861, 3.1579, 101.7116)
        assertTrue("Expected ~3.8 km, got $dist", dist in 3500.0..4200.0)
    }
}
