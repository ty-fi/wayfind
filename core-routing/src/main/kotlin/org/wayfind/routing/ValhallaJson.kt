package org.wayfind.routing

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.wayfind.model.DistanceUnits
import org.wayfind.model.Maneuver
import org.wayfind.model.ManeuverType
import org.wayfind.model.Route
import org.wayfind.model.Sign

// Wire format for the parts of a Valhalla route response we use (03 §3.2).
// Field names checked against valhalla docs/docs/api/route/api-reference.md.

@Serializable
internal data class RouteResponseJson(val trip: TripJson)

@Serializable
internal data class TripJson(
    val legs: List<LegJson>,
    val summary: SummaryJson,
    val units: String? = null,
)

@Serializable
internal data class SummaryJson(val length: Double, val time: Double)

@Serializable
internal data class LegJson(val shape: String, val maneuvers: List<ManeuverJson>)

@Serializable
internal data class ManeuverJson(
    val type: Int,
    val instruction: String = "",
    @SerialName("street_names") val streetNames: List<String> = emptyList(),
    @SerialName("begin_street_names") val beginStreetNames: List<String> = emptyList(),
    val length: Double = 0.0,
    val time: Double = 0.0,
    @SerialName("begin_shape_index") val beginShapeIndex: Int,
    @SerialName("end_shape_index") val endShapeIndex: Int,
    val sign: SignJson? = null,
    @SerialName("roundabout_exit_count") val roundaboutExitCount: Int? = null,
)

@Serializable
internal data class SignJson(
    @SerialName("exit_number_elements") val exitNumber: List<SignElementJson> = emptyList(),
    @SerialName("exit_branch_elements") val exitBranch: List<SignElementJson> = emptyList(),
    @SerialName("exit_toward_elements") val exitToward: List<SignElementJson> = emptyList(),
    @SerialName("exit_name_elements") val exitName: List<SignElementJson> = emptyList(),
)

@Serializable
internal data class SignElementJson(val text: String)

internal val valhallaJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

/** Parses a raw Valhalla route response. Only single-leg (two-location) trips are supported. */
fun parseValhallaRoute(json: String): Route {
    val trip = valhallaJson.decodeFromString<RouteResponseJson>(json).trip
    val leg = trip.legs.singleOrNull()
        ?: error("Expected exactly one leg, got ${trip.legs.size}")
    return Route(
        shape = decodePolyline(leg.shape, precision = 6),
        maneuvers = leg.maneuvers.map { it.toModel() },
        length = trip.summary.length,
        units = if (trip.units == "kilometers") DistanceUnits.KILOMETERS else DistanceUnits.MILES,
        timeSeconds = trip.summary.time,
    )
}

private fun ManeuverJson.toModel() = Maneuver(
    type = ManeuverType.fromCode(type),
    instruction = instruction,
    streetNames = streetNames,
    beginStreetNames = beginStreetNames,
    length = length,
    timeSeconds = time,
    beginShapeIndex = beginShapeIndex,
    endShapeIndex = endShapeIndex,
    sign = sign?.let { s ->
        Sign(
            exitNumbers = s.exitNumber.map { it.text },
            exitBranches = s.exitBranch.map { it.text },
            exitTowards = s.exitToward.map { it.text },
            exitNames = s.exitName.map { it.text },
        )
    },
    roundaboutExitCount = roundaboutExitCount,
)
