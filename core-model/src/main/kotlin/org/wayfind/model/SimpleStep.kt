package org.wayfind.model

/** One simplified, drive-screen instruction (03 §4). */
data class SimpleStep(
    val kind: StepKind,
    /** Text shown on the drive screen and spoken. Never contains distances or times. */
    val instruction: String,
    /** Display name of the road this step puts you on, or null if unnamed / not applicable. */
    val road: String?,
    /** Every normalized name of that road, for same-road checks (03 §4.2). */
    val roadNames: List<String>,
    /** Distance from this step's maneuver to the next step's, in meters. */
    val lengthMeters: Double,
    val beginShapeIndex: Int,
    val endShapeIndex: Int,
    /** True when a road name was expected but none was available (counted in tests). */
    val unnamed: Boolean,
    /** 1-based indices of the raw Valhalla maneuvers folded into this step. */
    val maneuverIndices: List<Int>,
)

enum class StepKind {
    START, TURN, SLIGHT_TURN, SHARP_TURN, UTURN,
    HIGHWAY_ENTRY, EXIT, FORK, CONTINUE, MERGE, NAME_CHANGE,
    ROUNDABOUT, JOG, FERRY, FERRY_EXIT, DESTINATION, OTHER,
}
