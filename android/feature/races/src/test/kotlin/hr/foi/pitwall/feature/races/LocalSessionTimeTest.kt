package hr.foi.pitwall.feature.races

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalSessionTimeTest {
    private val lasVegasRaceStart = Instant.parse("2026-11-22T04:00:00Z")

    @Test
    fun showsLasVegasOnSundayInZagreb() {
        val text = formatLocalTime(lasVegasRaceStart, ZoneId.of("Europe/Zagreb"))

        assertEquals("nedjelja 22.11. 05:00", text)
    }

    @Test
    fun showsLasVegasOnSaturdayInLosAngeles() {
        val text = formatLocalTime(lasVegasRaceStart, ZoneId.of("America/Los_Angeles"))

        assertEquals("subota 21.11. 20:00", text)
    }
}
