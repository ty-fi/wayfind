package org.wayfind.routing

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.wayfind.model.LatLng
import java.io.File

/**
 * Fetches each route in testdata/corpus.tsv that has no testdata/routes/{name}.json yet
 * (03 §8). Existing files are never refetched, so the corpus stays stable for golden tests.
 * Run with ./gradlew :core-routing:fetchCorpus
 */
@Tag("corpus")
class FetchCorpusTest {
    @Test
    fun `fetch missing corpus routes`(): Unit = runBlocking {
        val key = System.getenv("STADIA_API_KEY")
        assumeTrue(!key.isNullOrBlank(), "No Stadia API key configured")
        val testdata = File(System.getProperty("wayfind.testdata")!!)
        val client = StadiaRoutingClient(key!!)

        val rows = File(testdata, "corpus.tsv").readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
            .map { it.split('\t') }
        var fetched = 0
        val failures = mutableListOf<String>()
        for (c in rows) {
            val name = c[0].trim()
            val out = File(testdata, "routes/$name.json")
            if (out.exists()) continue
            try {
                val raw = client.routeRaw(latLng(c[2]), latLng(c[3]), id = name)
                parseValhallaRoute(raw) // fail early on anything we can't parse
                out.parentFile.mkdirs()
                out.writeText(raw)
                fetched++
                println("fetched $name")
            } catch (e: Exception) {
                failures += "$name: ${e.message}"
            }
        }
        println("Fetched $fetched new route(s); ${rows.size} in corpus.")
        failures.forEach { println("FAILED $it") }
        check(failures.isEmpty()) { "${failures.size} route(s) failed to fetch" }
    }

    private fun latLng(s: String): LatLng {
        val (lat, lng) = s.split(',').map { it.trim().toDouble() }
        return LatLng(lat, lng)
    }
}
