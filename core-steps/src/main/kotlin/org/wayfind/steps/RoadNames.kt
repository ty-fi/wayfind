package org.wayfind.steps

/**
 * Road-name handling (03 §4.2).
 *
 * Display rule (decided 2026-12-27): use the first name Valhalla gives, not a ranking
 * by road class. Valhalla already lists route numbers first on highways
 * ("I 885 North, Durham Freeway") and street names first on surface streets
 * ("South Roxboro Street, US 15 Business"), which matches what the signs say.
 * Same-road checks still use every name.
 */
object RoadNames {
    enum class RouteClass { INTERSTATE, US, STATE_OR_OTHER }

    // "I 40 West", "US-15 Business", "NC 147", "SR 7 N". Prefix of 1–3 capitals, then a number.
    private val routePattern = Regex("""^(I|[A-Z]{2,3})[\s-]+(\d+[A-Z]?)(?:\s+(.+))?$""")

    private val directionWords = mapOf(
        "N" to "North", "S" to "South", "E" to "East", "W" to "West",
        "NB" to "North", "SB" to "South", "EB" to "East", "WB" to "West",
    )
    private val directionNames = setOf("north", "south", "east", "west")

    /** "I 40 W" → "I-40 West", "US 15 Business" → "US-15 Business". Street names pass through trimmed. */
    fun normalize(name: String): String {
        val trimmed = name.trim().replace(Regex("""\s+"""), " ")
        val m = routePattern.matchEntire(trimmed) ?: return trimmed
        val (prefix, number, rest) = m.destructured
        val suffix = rest.split(' ').filter { it.isNotEmpty() }
            .joinToString(" ") { directionWords[it] ?: it }
        return if (suffix.isEmpty()) "$prefix-$number" else "$prefix-$number $suffix"
    }

    fun isRouteNumber(name: String): Boolean = routePattern.matchEntire(normalize(name)) != null

    fun routeClass(name: String): RouteClass? {
        val m = routePattern.matchEntire(normalize(name)) ?: return null
        return when (m.groupValues[1]) {
            "I" -> RouteClass.INTERSTATE
            "US" -> RouteClass.US
            else -> RouteClass.STATE_OR_OTHER
        }
    }

    /** True if a normalized route number ends in a direction word ("I-40 West"). */
    fun hasDirection(name: String): Boolean =
        isRouteNumber(name) && name.substringAfterLast(' ').lowercase() in directionNames

    /** Matching key: lowercase, and for route numbers without a trailing direction. */
    fun key(name: String): String {
        val n = normalize(name)
        val lower = n.lowercase()
        if (!isRouteNumber(n)) return lower
        val last = lower.substringAfterLast(' ', "")
        return if (last in directionNames) lower.substringBeforeLast(' ') else lower
    }

    /** Two roads are the same if any of their names share a key (03 §4.2). */
    fun sameRoad(a: Collection<String>, b: Collection<String>): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        val keys = a.mapTo(HashSet()) { key(it) }
        return b.any { key(it) in keys }
    }

    fun sameRoad(a: String, b: Collection<String>): Boolean = sameRoad(listOf(a), b)

    /**
     * If [road] is a route number with no direction and one of [candidates] is the same
     * route with a direction, return that one ("NC-147" + sign "NC 147 North" → "NC-147 North").
     */
    fun withDirection(road: String, candidates: Collection<String>): String {
        if (!isRouteNumber(road) || hasDirection(road)) return road
        return candidates.map(::normalize).firstOrNull { hasDirection(it) && key(it) == key(road) } ?: road
    }
}
