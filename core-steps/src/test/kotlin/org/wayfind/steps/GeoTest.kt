package org.wayfind.steps

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.wayfind.model.LatLng

class GeoTest {
    @Test
    fun `heading stays within the start maneuver even when it is tiny`() {
        // 6 m east, then a long way north (the next maneuver).
        val shape = listOf(LatLng(35.0, -78.0), LatLng(35.0, -77.99993), LatLng(35.01, -77.99993))
        assertEquals("east", Geo.headingWord(shape, 0, 1))
        assertEquals("north", Geo.headingWord(shape, 1, 2))
    }

    @Test
    fun `compass words`() {
        assertEquals("north", Geo.compassWord(359.0))
        assertEquals("northeast", Geo.compassWord(40.0))
        assertEquals("southwest", Geo.compassWord(225.0))
    }
}
