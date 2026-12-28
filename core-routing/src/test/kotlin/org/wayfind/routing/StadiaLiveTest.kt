package org.wayfind.routing

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.wayfind.model.LatLng
import java.io.File

/**
 * M0 smoke test (03 §9): the Stadia key works and a real route comes back.
 * Prints the raw maneuvers and saves the response to testdata/routes/ if not already there
 * (the saved copy is part of the corpus, so it isn't overwritten).
 * Skipped when no key is configured (local.properties `stadia.apiKey` or STADIA_API_KEY).
 * Costs ~20 Stadia credits per run.
 */
@Tag("live")
class StadiaLiveTest {
    @Test
    fun `fetches a route and prints raw maneuvers`(): Unit = runBlocking {
        val key = System.getenv("STADIA_API_KEY")
        assumeTrue(!key.isNullOrBlank(), "No Stadia API key configured; skipping live test")

        // Downtown Raleigh to downtown Durham: the 03 §4.5 worked-example corridor.
        val start = LatLng(35.7796, -78.6382)
        val dest = LatLng(35.9940, -78.8986)

        val raw = StadiaRoutingClient(key!!).routeRaw(start, dest, id = "m0-smoke")
        val route = parseValhallaRoute(raw)

        println("Route: %.1f %s, %.0f min, %d shape points, %d maneuvers".format(
            route.length, route.units.valhallaName, route.timeSeconds / 60, route.shape.size, route.maneuvers.size))
        route.maneuvers.forEachIndexed { i, m ->
            val sign = m.sign?.let { s ->
                listOfNotNull(
                    s.exitNumbers.takeIf { it.isNotEmpty() }?.joinToString(prefix = "exit "),
                    s.exitBranches.takeIf { it.isNotEmpty() }?.joinToString(prefix = "branch "),
                    s.exitTowards.takeIf { it.isNotEmpty() }?.joinToString(prefix = "toward "),
                    s.exitNames.takeIf { it.isNotEmpty() }?.joinToString(prefix = "name "),
                ).joinToString("; ", prefix = " [sign: ", postfix = "]")
            } ?: ""
            println("%2d. %-17s %-40s %6.2f  %s%s".format(
                i + 1, m.type, m.streetNames.joinToString(" / ").ifEmpty { "-" }, m.length, m.instruction, sign))
        }

        assertTrue(route.maneuvers.size >= 2)
        assertTrue(route.shape.size >= 2)
        route.maneuvers.forEach { assertTrue(it.endShapeIndex < route.shape.size) }

        System.getProperty("wayfind.testdata")?.let { dir ->
            val file = File(dir, "routes/m0-raleigh-durham.json")
            if (!file.exists()) file.apply { parentFile.mkdirs() }.writeText(raw)
        }
    }
}
