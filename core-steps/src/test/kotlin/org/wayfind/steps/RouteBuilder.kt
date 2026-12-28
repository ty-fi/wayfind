package org.wayfind.steps

import org.wayfind.model.DistanceUnits
import org.wayfind.model.LatLng
import org.wayfind.model.Maneuver
import org.wayfind.model.ManeuverType
import org.wayfind.model.Route
import org.wayfind.model.Sign

/**
 * Builds synthetic routes for rule tests. Lengths are in miles. The shape runs due north,
 * one point per maneuver boundary, so the start step reads "Head north".
 */
class RouteBuilder {
    private val maneuvers = mutableListOf<Maneuver>()

    fun m(
        type: ManeuverType,
        vararg names: String,
        miles: Double = 1.0,
        begin: List<String> = emptyList(),
        exit: String? = null,
        branch: List<String> = emptyList(),
        toward: List<String> = emptyList(),
        roundaboutExit: Int? = null,
    ) = apply {
        val i = maneuvers.size
        val sign = if (exit != null || branch.isNotEmpty() || toward.isNotEmpty()) {
            Sign(listOfNotNull(exit), branch, toward, emptyList())
        } else null
        maneuvers += Maneuver(
            type = type, instruction = "valhalla text $i", streetNames = names.toList(),
            beginStreetNames = begin, length = miles, timeSeconds = 60.0,
            beginShapeIndex = i, endShapeIndex = i + 1, sign = sign, roundaboutExitCount = roundaboutExit,
        )
    }

    fun build(): Route {
        val shape = (0..maneuvers.size).map { LatLng(35.0 + it * 0.01, -78.0) }
        return Route(shape, maneuvers, maneuvers.sumOf { it.length }, DistanceUnits.MILES, 0.0)
    }
}

fun route(block: RouteBuilder.() -> Unit): Route = RouteBuilder().apply(block).build()

fun instructions(route: Route, dest: String? = null): List<String> =
    StepSimplifier.simplify(route, dest).map { it.instruction }
