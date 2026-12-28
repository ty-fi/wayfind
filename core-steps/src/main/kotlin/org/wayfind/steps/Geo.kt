package org.wayfind.steps

import org.wayfind.model.LatLng
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

internal object Geo {
    private const val R = 6_371_000.0

    fun distanceMeters(a: LatLng, b: LatLng): Double {
        val dLat = Math.toRadians(b.lat - a.lat)
        val dLng = Math.toRadians(b.lng - a.lng)
        val h = sin(dLat / 2).let { it * it } +
            cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLng / 2).let { it * it }
        return 2 * R * atan2(sqrt(h), sqrt(1 - h))
    }

    /** Initial bearing from [a] to [b], degrees clockwise from north, 0–360. */
    fun bearing(a: LatLng, b: LatLng): Double {
        val lat1 = Math.toRadians(a.lat)
        val lat2 = Math.toRadians(b.lat)
        val dLng = Math.toRadians(b.lng - a.lng)
        val y = sin(dLng) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLng)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    private val compass = listOf("north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest")

    fun compassWord(bearing: Double): String = compass[((bearing / 45.0).roundToInt()) % 8]

    /**
     * Compass direction of travel along shape[fromIndex..toIndex]: bearing to the first point
     * at least [minMeters] away (so a tiny first segment doesn't skew it), or to [toIndex] if
     * the whole span is shorter. Never looks past [toIndex], which would read the next turn.
     */
    fun headingWord(shape: List<LatLng>, fromIndex: Int, toIndex: Int, minMeters: Double = 30.0): String? {
        val origin = shape.getOrNull(fromIndex) ?: return null
        val end = toIndex.coerceAtMost(shape.lastIndex)
        val span = (fromIndex + 1..end).map { shape[it] }
        val target = span.firstOrNull { distanceMeters(origin, it) >= minMeters }
            ?: span.lastOrNull { it != origin }
            ?: return null
        return compassWord(bearing(origin, target))
    }
}
