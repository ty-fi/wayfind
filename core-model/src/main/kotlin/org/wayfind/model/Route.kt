package org.wayfind.model

data class LatLng(val lat: Double, val lng: Double)

/** A parsed route: the decoded shape plus Valhalla's raw maneuvers (03 §3.2). */
data class Route(
    val shape: List<LatLng>,
    val maneuvers: List<Maneuver>,
    /** Total length in the units requested from the router. */
    val length: Double,
    val units: DistanceUnits,
    /** Total time in seconds. */
    val timeSeconds: Double,
)

enum class DistanceUnits(val valhallaName: String) {
    MILES("miles"),
    KILOMETERS("kilometers"),
}

/** One raw Valhalla maneuver, before step simplification. */
data class Maneuver(
    val type: ManeuverType,
    /** Valhalla's own instruction text; used only as a fallback. */
    val instruction: String,
    val streetNames: List<String>,
    val beginStreetNames: List<String>,
    /** In the units requested from the router. */
    val length: Double,
    val timeSeconds: Double,
    val beginShapeIndex: Int,
    val endShapeIndex: Int,
    val sign: Sign?,
    val roundaboutExitCount: Int?,
)

data class Sign(
    val exitNumbers: List<String>,
    val exitBranches: List<String>,
    val exitTowards: List<String>,
    val exitNames: List<String>,
)
