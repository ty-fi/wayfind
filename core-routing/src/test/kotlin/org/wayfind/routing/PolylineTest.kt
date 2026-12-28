package org.wayfind.routing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.wayfind.model.LatLng

class PolylineTest {
    @Test
    fun `decodes Google's reference polyline at precision 5`() {
        // Example from Google's polyline algorithm documentation.
        val points = decodePolyline("_p~iF~ps|U_ulLnnqC_mqNvxq`@", precision = 5)
        assertEquals(listOf(LatLng(38.5, -120.2), LatLng(40.7, -120.95), LatLng(43.252, -126.453)), points)
    }

    @Test
    fun `precision 6 scales by 1e6`() {
        // Same encoded string read at precision 6 is 10x smaller.
        val p = decodePolyline("_p~iF~ps|U", precision = 6).single()
        assertEquals(3.85, p.lat, 1e-9)
        assertEquals(-12.02, p.lng, 1e-9)
    }
}
