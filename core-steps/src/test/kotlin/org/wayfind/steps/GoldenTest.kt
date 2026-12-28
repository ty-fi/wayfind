package org.wayfind.steps

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.TestFactory
import org.wayfind.model.DistanceUnits
import org.wayfind.routing.parseValhallaRoute
import java.io.File

/**
 * Golden-file tests over the corpus (03 §8): each testdata/routes/{name}.json is simplified
 * and compared with testdata/expected/{name}.txt.
 *
 * - Missing expected file: written, and the test passes. Review it before committing.
 * - Different output: the test fails. Review the diff, then accept with
 *   `./gradlew :core-steps:test -PupdateGolden` or fix the simplifier.
 */
class GoldenTest {
    private val testdata = File(System.getProperty("wayfind.testdata") ?: "../testdata")
    private val update = System.getProperty("wayfind.updateGolden").toBoolean()

    @TestFactory
    fun corpus(): List<DynamicTest> {
        val routes = File(testdata, "routes").listFiles { f -> f.extension == "json" }.orEmpty().sortedBy { it.name }
        val destNames = Corpus.load(File(testdata, "corpus.tsv")).associate { it.name to it.destName }
        return routes.map { file ->
            val name = file.nameWithoutExtension
            DynamicTest.dynamicTest(name) {
                val actual = render(name, file.readText(), destNames[name])
                val expectedFile = File(testdata, "expected/$name.txt")
                when {
                    update || !expectedFile.exists() -> {
                        val changed = !expectedFile.exists() || expectedFile.readText() != actual
                        expectedFile.parentFile.mkdirs()
                        expectedFile.writeText(actual)
                        if (changed) println("Golden ${if (update) "updated" else "written"}: expected/$name.txt — review it")
                    }
                    else -> assertEquals(expectedFile.readText(), actual, "Simplifier output changed for $name")
                }
            }
        }
    }

    private fun render(name: String, json: String, destName: String?): String {
        val route = parseValhallaRoute(json)
        val steps = StepSimplifier.simplify(route, destName)
        val (perMeter, unit) = when (route.units) {
            DistanceUnits.MILES -> 1 / 1609.344 to "mi"
            DistanceUnits.KILOMETERS -> 1 / 1000.0 to "km"
        }
        return buildString {
            appendLine("# $name: ${route.maneuvers.size} maneuvers -> ${steps.size} steps, ${steps.count { it.unnamed }} unnamed")
            steps.forEachIndexed { i, s ->
                val ms = s.maneuverIndices.let { if (it.size == 1) "m${it[0]}" else "m${it.first()}-${it.last()}" }
                val shown = DriveDistance.approachMeters(steps, i)?.let { DriveDistance.label(it, route.units) }
                appendLine("%2d. %s%s".format(i + 1, shown?.let { "[${it.text}] " } ?: "", s.instruction))
                appendLine("      %s · %.2f %s%s".format(ms, s.lengthMeters * perMeter, unit, if (s.unnamed) " · UNNAMED" else ""))
            }
        }
    }
}

/** One row of testdata/corpus.tsv. */
data class CorpusEntry(val name: String, val category: String, val destName: String?)

object Corpus {
    /** Columns: name, category, start "lat,lng", destination "lat,lng", destination name. '#' starts a comment. */
    fun load(file: File): List<CorpusEntry> = if (!file.exists()) emptyList() else
        file.readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { line ->
            val c = line.split('\t')
            CorpusEntry(c[0].trim(), c.getOrElse(1) { "" }.trim(), c.getOrNull(4)?.trim()?.ifEmpty { null })
        }
}
