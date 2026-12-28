package org.wayfind.model

/**
 * Valhalla maneuver types (03 §4.1). Unrecognized codes map to [UNKNOWN] so new
 * router versions don't crash parsing.
 */
enum class ManeuverType(val code: Int) {
    NONE(0),
    START(1), START_RIGHT(2), START_LEFT(3),
    DESTINATION(4), DESTINATION_RIGHT(5), DESTINATION_LEFT(6),
    BECOMES(7),
    CONTINUE(8),
    SLIGHT_RIGHT(9), RIGHT(10), SHARP_RIGHT(11),
    UTURN_RIGHT(12), UTURN_LEFT(13),
    SHARP_LEFT(14), LEFT(15), SLIGHT_LEFT(16),
    RAMP_STRAIGHT(17), RAMP_RIGHT(18), RAMP_LEFT(19),
    EXIT_RIGHT(20), EXIT_LEFT(21),
    STAY_STRAIGHT(22), STAY_RIGHT(23), STAY_LEFT(24),
    MERGE(25),
    ROUNDABOUT_ENTER(26), ROUNDABOUT_EXIT(27),
    FERRY_ENTER(28), FERRY_EXIT(29),
    // Not in 03 §4.1, but Valhalla emits them (proto/descriptors/directions.proto).
    MERGE_RIGHT(37), MERGE_LEFT(38),
    UNKNOWN(-1);

    companion object {
        private val byCode = entries.associateBy { it.code }
        fun fromCode(code: Int): ManeuverType = byCode[code] ?: UNKNOWN
    }
}
