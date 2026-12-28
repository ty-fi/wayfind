package org.wayfind.steps

import org.wayfind.model.DistanceUnits
import org.wayfind.model.SimpleStep
import kotlin.math.roundToInt

/**
 * The static distance shown with each drive-screen instruction (03 §4.4.1): how far the step is
 * from the step before it. Fixed when the instruction appears; it does not count down.
 *
 * Rounding: under 2 units, to the nearest quarter; from 2 up, to the nearest whole unit.
 * Below an eighth of a unit (rounds to zero) no distance is shown.
 */
object DriveDistance {
    data class Label(val text: String, val spoken: String)

    private const val METERS_PER_MILE = 1609.344

    /** Distance from the previous step to step [i]; null for the first step. */
    fun approachMeters(steps: List<SimpleStep>, i: Int): Double? =
        if (i <= 0 || i >= steps.size) null else steps[i - 1].lengthMeters

    /** Rounded distance in quarters of a unit (4 = one unit), or null when it rounds to zero. */
    fun roundQuarters(distance: Double): Int? {
        val quarters = if (distance < 2.0) (distance * 4).roundToInt() else distance.roundToInt() * 4
        return if (quarters <= 0) null else quarters
    }

    fun label(meters: Double, units: DistanceUnits): Label? {
        val perUnit = if (units == DistanceUnits.MILES) METERS_PER_MILE else 1000.0
        val q = roundQuarters(meters / perUnit) ?: return null
        val (abbr, one, many) = if (units == DistanceUnits.MILES) Triple("mi", "mile", "miles")
            else Triple("km", "kilometer", "kilometers")
        val whole = q / 4
        val frac = q % 4
        val glyph = listOf("", "¼", "½", "¾")[frac]
        val text = "In ${if (whole == 0) "" else whole.toString()}$glyph $abbr"
        val spoken = when {
            whole == 0 && frac == 1 -> "In a quarter $one"
            whole == 0 && frac == 2 -> "In half a $one"
            whole == 0 -> "In three quarters of a $one"
            frac == 0 -> "In $whole ${if (whole == 1) one else many}"
            else -> "In $whole and ${listOf("", "a quarter", "a half", "three quarter")[frac]} $many"
        }
        return Label(text, spoken)
    }

    /** "In 6 miles, take exit 279B …": the spoken line, said once when the step appears. */
    fun spokenInstruction(label: Label?, instruction: String): String =
        if (label == null) instruction
        else "${label.spoken}, ${instruction.replaceFirstChar { it.lowercase() }}"
}
