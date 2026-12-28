package org.wayfind.routing

import org.wayfind.model.LatLng

/** Decodes a Google-style encoded polyline. Valhalla uses precision 6, not Google's 5. */
fun decodePolyline(encoded: String, precision: Int = 6): List<LatLng> {
    val factor = Math.pow(10.0, precision.toDouble())
    val out = ArrayList<LatLng>(encoded.length / 4)
    var index = 0
    var lat = 0L
    var lng = 0L
    while (index < encoded.length) {
        for (coord in 0..1) {
            var result = 0L
            var shift = 0
            var b: Int
            do {
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f).toLong() shl shift)
                shift += 5
            } while (b >= 0x20)
            val delta = if (result and 1L != 0L) (result shr 1).inv() else result shr 1
            if (coord == 0) lat += delta else lng += delta
        }
        out += LatLng(lat / factor, lng / factor)
    }
    return out
}
