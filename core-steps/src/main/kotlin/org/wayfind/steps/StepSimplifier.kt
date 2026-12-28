package org.wayfind.steps

import org.wayfind.model.DistanceUnits
import org.wayfind.model.ManeuverType
import org.wayfind.model.ManeuverType.*
import org.wayfind.model.Route
import org.wayfind.model.Sign
import org.wayfind.model.SimpleStep
import org.wayfind.model.StepKind

/**
 * Turns Valhalla's raw maneuvers into the few instructions shown while driving (03 §4.3).
 * Rules plus templates only; no LLM. Each rule is a separate function over a list of steps
 * so it can be tested alone.
 */
object StepSimplifier {
    /** Rule 7: a turn followed by another turn within this distance is a jog. */
    const val JOG_MAX_METERS = 150.0

    /**
     * Rule 5: an exit or ramp only absorbs a following fork or merge while the part before
     * it is shorter than this. Without it, "exit, then 6 miles on US-70, then keep left
     * onto I-40" would collapse into one step. Not in the spec; tune with the corpus.
     */
    const val RAMP_MAX_METERS = 1_500.0

    fun simplify(route: Route, destinationName: String? = null): List<SimpleStep> {
        var steps = parse(route)
        steps = dropContinues(steps)
        steps = dropSameRoadForks(steps)
        steps = nameChanges(steps)
        steps = collapseExits(steps)
        steps = collapseRoundabouts(steps)
        steps = mergeJogs(steps)
        steps = finalCheck(steps)
        return steps.map { render(it, route, destinationName) }
    }

    // ---------------------------------------------------------------- working representation

    internal data class Step(
        val type: ManeuverType,
        /** Normalized names of the road travelled during this step. */
        val names: List<String>,
        /** Normalized names at the transition point (begin_street_names), if Valhalla gave them. */
        val beginNames: List<String>,
        val sign: Sign?,
        val lengthMeters: Double,
        val begin: Int,
        val end: Int,
        val roundaboutExitCount: Int?,
        val fallback: String,
        val maneuvers: List<Int>,
        /** Set by rules that decide the kind themselves (collapsed exits, roundabouts, jogs). */
        val kind: StepKind? = null,
        /** Display road chosen by a collapsing rule. */
        val road: String? = null,
        val exitNumber: String? = null,
        val toward: String? = null,
        /** For jogs: the two turns, as they were before merging. */
        val jogFirst: Step? = null,
        val jogSecond: Step? = null,
        /** End of the original start maneuver's shape, for the start heading (rule 8). */
        val startEnd: Int = end,
    )

    /** Fold [next] into this step: it keeps this step's action and gains [next]'s distance. */
    private fun Step.absorb(next: Step) = copy(
        lengthMeters = lengthMeters + next.lengthMeters,
        end = next.end,
        maneuvers = maneuvers + next.maneuvers,
    )

    private val CONTINUES = setOf(CONTINUE, STAY_STRAIGHT)
    private val SIDE_FORKS = setOf(STAY_RIGHT, STAY_LEFT)
    private val FORKS = setOf(STAY_STRAIGHT, STAY_RIGHT, STAY_LEFT)
    private val MERGES = setOf(MERGE, MERGE_RIGHT, MERGE_LEFT)
    private val RAMPS = setOf(RAMP_STRAIGHT, RAMP_RIGHT, RAMP_LEFT)
    private val EXITS = setOf(EXIT_RIGHT, EXIT_LEFT)
    private val TURNS = setOf(SLIGHT_RIGHT, RIGHT, SHARP_RIGHT, SHARP_LEFT, LEFT, SLIGHT_LEFT)
    private val STARTS = setOf(START, START_RIGHT, START_LEFT)
    private val DESTINATIONS = setOf(DESTINATION, DESTINATION_RIGHT, DESTINATION_LEFT)

    // ---------------------------------------------------------------- rules

    /** Rule 1. */
    internal fun parse(route: Route): List<Step> {
        val toMeters = if (route.units == DistanceUnits.KILOMETERS) 1000.0 else 1609.344
        return route.maneuvers.mapIndexed { i, m ->
            Step(
                type = m.type,
                names = m.streetNames.map(RoadNames::normalize),
                beginNames = m.beginStreetNames.map(RoadNames::normalize),
                sign = m.sign,
                lengthMeters = m.length * toMeters,
                begin = m.beginShapeIndex,
                end = m.endShapeIndex,
                roundaboutExitCount = m.roundaboutExitCount,
                fallback = m.instruction.trim().removeSuffix("."),
                maneuvers = listOf(i + 1),
            )
        }
    }

    /** Rule 2: drop continue / stay straight when the road stays the same. */
    internal fun dropContinues(steps: List<Step>): List<Step> = foldInto(steps) { prev, s ->
        s.type in CONTINUES && (s.names.isEmpty() || RoadNames.sameRoad(prev.names, s.names))
    }

    /**
     * Rule 3: drop stay left / right when the road is the same before and after.
     * A fork is kept, even on a shared name, if its sign shows an exit number or a branch to a
     * different road: I-885 North and NC-147 share "Durham Freeway", but the split is a real choice.
     */
    internal fun dropSameRoadForks(steps: List<Step>): List<Step> = foldInto(steps) { prev, s ->
        s.type in SIDE_FORKS && RoadNames.sameRoad(prev.names, s.names) && !s.sign.marksNewRoad(prev.names)
    }

    private fun Sign?.marksNewRoad(prevNames: List<String>): Boolean {
        if (this == null) return false
        return exitNumbers.isNotEmpty() || exitBranches.any { !RoadNames.sameRoad(it, prevNames) }
    }

    /** Rule 4: keep "becomes" only when the new name is a different road. */
    internal fun nameChanges(steps: List<Step>): List<Step> = foldInto(steps) { prev, s ->
        s.type == BECOMES && (s.names.isEmpty() || RoadNames.sameRoad(prev.names, s.names))
    }

    /**
     * Rule 5: a ramp or exit, optionally followed by a fork and/or a merge, becomes one step.
     * The merge's road (else the sign's branch, else the last part's road) is the destination road.
     */
    internal fun collapseExits(steps: List<Step>): List<Step> {
        val out = ArrayList<Step>(steps.size)
        var i = 0
        while (i < steps.size) {
            val s = steps[i]
            if (s.type !in RAMPS && s.type !in EXITS) {
                out += s; i++; continue
            }
            val parts = mutableListOf(s)
            var j = i + 1
            if (j < steps.size && steps[j].type in FORKS && parts.last().lengthMeters < RAMP_MAX_METERS) {
                parts += steps[j]; j++
            }
            if (j < steps.size && steps[j].type in MERGES && parts.last().lengthMeters < RAMP_MAX_METERS) {
                parts += steps[j]; j++
            }
            out += collapse(parts)
            i = j
        }
        return out
    }

    private fun collapse(parts: List<Step>): Step {
        val first = parts.first()
        val last = parts.last()
        val merge = parts.firstOrNull { it.type in MERGES }
        val signs = parts.mapNotNull { it.sign }
        val branches = signs.flatMap { it.exitBranches }.map(RoadNames::normalize)
        val exitNumber = signs.firstNotNullOfOrNull { it.exitNumbers.firstOrNull() }

        val rawRoad = merge?.names?.firstOrNull()
            ?: branches.firstOrNull()
            ?: last.names.firstOrNull()
            ?: first.names.firstOrNull()
        val road = rawRoad?.let { RoadNames.withDirection(it, branches + last.names) }
        val toward = signs.flatMap { it.exitTowards }.map(RoadNames::normalize)
            .firstOrNull { road == null || !RoadNames.sameRoad(it, listOf(road)) }

        val kind = if (first.type in RAMPS && exitNumber == null && road != null) StepKind.HIGHWAY_ENTRY else StepKind.EXIT
        val merged = parts.drop(1).fold(first) { acc, p -> acc.absorb(p) }
        return merged.copy(
            kind = kind,
            road = road,
            names = (listOfNotNull(road) + last.names).distinct(),
            exitNumber = exitNumber,
            toward = toward,
        )
    }

    /** Rule 6: roundabout enter + exit becomes one step. */
    internal fun collapseRoundabouts(steps: List<Step>): List<Step> {
        val out = ArrayList<Step>(steps.size)
        var i = 0
        while (i < steps.size) {
            val s = steps[i]
            if (s.type == ROUNDABOUT_ENTER) {
                val exit = steps.getOrNull(i + 1)?.takeIf { it.type == ROUNDABOUT_EXIT }
                val combined = if (exit != null) s.absorb(exit).copy(names = exit.names) else s
                out += combined.copy(kind = StepKind.ROUNDABOUT)
                i += if (exit != null) 2 else 1
            } else {
                out += s; i++
            }
        }
        return out
    }

    /** Rule 7: two turns where the first is followed by the second within [JOG_MAX_METERS]. At most two per step. */
    internal fun mergeJogs(steps: List<Step>): List<Step> {
        val out = ArrayList<Step>(steps.size)
        var i = 0
        while (i < steps.size) {
            val s = steps[i]
            val next = steps.getOrNull(i + 1)
            if (s.isPlainTurn() && next != null && next.isPlainTurn() && s.lengthMeters < JOG_MAX_METERS) {
                out += s.absorb(next).copy(
                    kind = StepKind.JOG,
                    names = next.names,
                    beginNames = next.beginNames,
                    sign = next.sign,
                    jogFirst = s,
                    jogSecond = next,
                )
                i += 2
            } else {
                out += s; i++
            }
        }
        return out
    }

    private fun Step.isPlainTurn() = kind == null && type in TURNS

    /** Rule 10: no two consecutive steps on the same road with no action between them. */
    internal fun finalCheck(steps: List<Step>): List<Step> = foldInto(steps) { prev, s ->
        s.kind == null && (s.type in CONTINUES || s.type in MERGES || s.type == BECOMES) &&
            RoadNames.sameRoad(prev.names, s.names)
    }

    /** Walks [steps], folding a step into the previous kept one when [shouldFold] says so. */
    private inline fun foldInto(steps: List<Step>, shouldFold: (prev: Step, step: Step) -> Boolean): List<Step> {
        val out = ArrayList<Step>(steps.size)
        for (s in steps) {
            val prev = out.lastOrNull()
            if (prev != null && prev.type !in DESTINATIONS && shouldFold(prev, s)) {
                out[out.size - 1] = prev.absorb(s)
            } else {
                out += s
            }
        }
        return out
    }

    // ---------------------------------------------------------------- templates (03 §4.4)

    private fun side(t: ManeuverType) = when (t) {
        SLIGHT_RIGHT, RIGHT, SHARP_RIGHT, UTURN_RIGHT, RAMP_RIGHT, EXIT_RIGHT, STAY_RIGHT,
        MERGE_RIGHT, START_RIGHT, DESTINATION_RIGHT -> "right"
        SLIGHT_LEFT, LEFT, SHARP_LEFT, UTURN_LEFT, RAMP_LEFT, EXIT_LEFT, STAY_LEFT,
        MERGE_LEFT, START_LEFT, DESTINATION_LEFT -> "left"
        else -> "straight"
    }

    /** Name for the road a step puts you on: first name at the turn, else first name, else sign text. */
    private fun Step.displayRoad(): String? {
        road?.let { return it }
        val branches = sign?.exitBranches.orEmpty().map(RoadNames::normalize)
        val first = beginNames.firstOrNull() ?: names.firstOrNull() ?: branches.firstOrNull() ?: return null
        return RoadNames.withDirection(first, branches + names)
    }

    private fun ordinal(n: Int) = when (n) {
        1 -> "first"; 2 -> "second"; 3 -> "third"; 4 -> "fourth"; 5 -> "fifth"
        6 -> "sixth"; 7 -> "seventh"; 8 -> "eighth"
        else -> "${n}th"
    }

    private fun onto(road: String?) = road?.let { " onto $it" } ?: ""

    private fun turnPhrase(s: Step, road: String?): String {
        val dir = side(s.type)
        val verb = when (s.type) {
            SLIGHT_LEFT, SLIGHT_RIGHT -> "Bear $dir"
            SHARP_LEFT, SHARP_RIGHT -> "Sharp $dir"
            else -> "Turn $dir"
        }
        return verb + onto(road)
    }

    internal fun render(s: Step, route: Route, destinationName: String?): SimpleStep {
        val road = s.displayRoad()
        val kind = s.kind ?: when (s.type) {
            in STARTS -> StepKind.START
            in DESTINATIONS -> StepKind.DESTINATION
            RIGHT, LEFT -> StepKind.TURN
            SLIGHT_RIGHT, SLIGHT_LEFT -> StepKind.SLIGHT_TURN
            SHARP_RIGHT, SHARP_LEFT -> StepKind.SHARP_TURN
            UTURN_RIGHT, UTURN_LEFT -> StepKind.UTURN
            in FORKS -> StepKind.FORK
            CONTINUE -> StepKind.CONTINUE
            in MERGES -> StepKind.MERGE
            BECOMES -> StepKind.NAME_CHANGE
            ROUNDABOUT_EXIT -> StepKind.CONTINUE
            FERRY_ENTER -> StepKind.FERRY
            FERRY_EXIT -> StepKind.FERRY_EXIT
            else -> StepKind.OTHER
        }

        val text = when (kind) {
            StepKind.START -> {
                val dir = Geo.headingWord(route.shape, s.begin, s.startEnd)
                when {
                    dir == null -> "Start" + (road?.let { " on $it" } ?: "")
                    road == null -> "Head $dir"
                    else -> "Head $dir on $road"
                }
            }
            StepKind.TURN, StepKind.SLIGHT_TURN, StepKind.SHARP_TURN -> turnPhrase(s, road)
            StepKind.UTURN -> "Make a U-turn" + onto(road)
            StepKind.HIGHWAY_ENTRY -> "Take $road"
            StepKind.EXIT -> buildString {
                append(if (s.exitNumber != null) "Take exit ${s.exitNumber}" else "Take the exit")
                s.toward?.let { append(" toward $it") }
                append(onto(road))
            }
            StepKind.FORK -> buildString {
                append("Keep ${side(s.type)}")
                s.sign?.exitNumbers?.firstOrNull()?.let { append(" at exit $it") }
                append(onto(road))
            }
            StepKind.CONTINUE -> "Continue" + onto(road)
            StepKind.MERGE -> "Merge" + onto(road)
            StepKind.NAME_CHANGE -> "Road becomes ${road ?: "unnamed"}"
            StepKind.ROUNDABOUT -> buildString {
                append("At the roundabout, ")
                append(s.roundaboutExitCount?.let { "take the ${ordinal(it)} exit" } ?: "take the exit")
                append(onto(road))
            }
            StepKind.JOG -> {
                val first = s.jogFirst!!
                val a = turnPhrase(first, first.displayRoad()).removePrefix("Turn ").replaceFirstChar { it.uppercase() }
                "$a, then a quick ${side(s.jogSecond!!.type)}" + onto(road)
            }
            StepKind.FERRY -> "Take the ferry" + (road?.let { " ($it)" } ?: "")
            StepKind.FERRY_EXIT -> "Leave the ferry" + onto(road)
            StepKind.DESTINATION -> {
                val dest = destinationName ?: "your destination"
                when (s.type) {
                    DESTINATION_RIGHT, DESTINATION_LEFT ->
                        "$dest is on your ${side(s.type)}".replaceFirstChar { it.uppercase() }
                    else -> "Arrive at $dest"
                }
            }
            StepKind.OTHER -> s.fallback.ifEmpty { "Continue" }
        }

        val needsRoad = kind !in setOf(StepKind.DESTINATION, StepKind.OTHER, StepKind.FERRY)
        return SimpleStep(
            kind = kind,
            instruction = text,
            road = road.takeIf { kind != StepKind.DESTINATION },
            roadNames = s.names,
            lengthMeters = s.lengthMeters,
            beginShapeIndex = s.begin,
            endShapeIndex = s.end,
            unnamed = needsRoad && road == null,
            maneuverIndices = s.maneuvers,
        )
    }
}
