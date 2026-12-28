package org.wayfind.steps

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.wayfind.model.ManeuverType.*

class StepSimplifierTest {
    /** 03 §4.5, with Valhalla-style names ("I 440 West"). */
    @Test
    fun `worked example from the spec`() {
        val r = route {
            m(START, "Glenwood Avenue", miles = 0.3)
            m(CONTINUE, "Glenwood Avenue", miles = 0.8)
            m(RIGHT, "Wade Avenue", miles = 1.1)
            m(RAMP_RIGHT, miles = 0.2, toward = listOf("I 440 West"))
            m(MERGE, "I 440 West", miles = 3.0)
            m(STAY_LEFT, "I 440 West", "I 40 West", miles = 0.4)
            m(EXIT_RIGHT, miles = 0.3, exit = "293", toward = listOf("Durham"))
            m(MERGE, "I 40 West", miles = 18.0)
            m(EXIT_RIGHT, miles = 0.4, exit = "279B", toward = listOf("Durham Freeway"))
            m(MERGE, "NC 147 North", miles = 6.0)
            m(DESTINATION_RIGHT, miles = 0.0)
        }
        assertEquals(
            listOf(
                "Head north on Glenwood Avenue",
                "Turn right onto Wade Avenue",
                "Take I-440 West",
                "Take exit 293 toward Durham onto I-40 West",
                "Take exit 279B toward Durham Freeway onto NC-147 North",
                "Whole Foods is on your right",
            ),
            instructions(r, "Whole Foods"),
        )
    }

    @Test
    fun `continue on a new road is kept, same road is dropped`() {
        val r = route {
            m(START, "Main Street")
            m(CONTINUE, "Main Street")
            m(CONTINUE, "Oak Street")
            m(DESTINATION)
        }
        assertEquals(listOf("Head north on Main Street", "Continue onto Oak Street", "Arrive at your destination"), instructions(r))
    }

    @Test
    fun `dropped steps add their length to the previous step`() {
        val r = route {
            m(START, "Main Street", miles = 1.0)
            m(CONTINUE, "Main Street", miles = 2.0)
            m(DESTINATION, miles = 0.0)
        }
        val steps = StepSimplifier.simplify(r)
        assertEquals(3.0 * 1609.344, steps[0].lengthMeters, 1e-6)
        assertEquals(listOf(1, 2), steps[0].maneuverIndices)
    }

    @Test
    fun `fork on a shared name is kept when the sign shows a new route`() {
        val r = route {
            m(START, "I 885 North", "Durham Freeway", miles = 3.0)
            m(STAY_LEFT, "NC 147", "Durham Freeway", exit = "9", branch = listOf("NC 147 North"), toward = listOf("Durham Downtown"))
            m(DESTINATION)
        }
        assertEquals("Keep left at exit 9 onto NC-147 North", instructions(r)[1])
    }

    @Test
    fun `fork staying on the same road is dropped`() {
        val r = route {
            m(START, "I 440 West", miles = 3.0)
            m(STAY_LEFT, "I 440 West", "I 40 West")
            m(DESTINATION)
        }
        assertEquals(listOf("Head north on I-440 West", "Arrive at your destination"), instructions(r))
    }

    @Test
    fun `name change only when the road really changes`() {
        val r = route {
            m(START, "Main Street")
            m(BECOMES, "Main Street", "US 1")
            m(BECOMES, "Capital Boulevard")
            m(DESTINATION)
        }
        assertEquals(listOf("Head north on Main Street", "Road becomes Capital Boulevard", "Arrive at your destination"), instructions(r))
    }

    @Test
    fun `exit without a number uses the sign branch as the road`() {
        val r = route {
            m(START, "North McDowell Street", miles = 1.0)
            m(EXIT_RIGHT, "US 70", "NC 50", miles = 6.0, branch = listOf("Wade Avenue"), toward = listOf("I 40 West"))
            m(STAY_LEFT, "I 40 West", miles = 9.0)
            m(DESTINATION)
        }
        assertEquals(
            listOf(
                "Head north on North McDowell Street",
                "Take the exit toward I-40 West onto Wade Avenue",
                "Keep left onto I-40 West", // not absorbed: 6 miles is not a ramp
                "Arrive at your destination",
            ),
            instructions(r),
        )
    }

    @Test
    fun `exit absorbs a ramp fork and merge`() {
        val r = route {
            m(START, "I 40 West", miles = 5.0)
            m(EXIT_RIGHT, miles = 0.2, exit = "289", toward = listOf("Wade Avenue"))
            m(STAY_RIGHT, miles = 0.2, branch = listOf("I 440 East"))
            m(MERGE_LEFT, "I 440 East", miles = 4.0)
            m(DESTINATION)
        }
        assertEquals("Take exit 289 toward Wade Avenue onto I-440 East", instructions(r)[1])
        assertEquals(listOf(2, 3, 4), StepSimplifier.simplify(r)[1].maneuverIndices)
    }

    @Test
    fun `roundabout`() {
        val r = route {
            m(START, "Main Street")
            m(ROUNDABOUT_ENTER, "Main Street", miles = 0.05, roundaboutExit = 2)
            m(ROUNDABOUT_EXIT, "Oak Street")
            m(DESTINATION)
        }
        assertEquals("At the roundabout, take the second exit onto Oak Street", instructions(r)[1])
    }

    @Test
    fun `short turn pairs become one jog step, at most two turns each`() {
        val r = route {
            m(START, "Main Street")
            m(RIGHT, "Oak Street", miles = 0.05)
            m(LEFT, "Elm Street", miles = 0.05)
            m(RIGHT, "Pine Street", miles = 1.0)
            m(DESTINATION)
        }
        assertEquals(
            listOf(
                "Head north on Main Street",
                "Right onto Oak Street, then a quick left onto Elm Street",
                "Turn right onto Pine Street",
                "Arrive at your destination",
            ),
            instructions(r),
        )
    }

    @Test
    fun `turns use the name at the transition point`() {
        val r = route {
            m(START, "East Edenton Street")
            m(RIGHT, "US 70", "US 401", begin = listOf("North McDowell Street", "US 70", "US 401"))
            m(DESTINATION)
        }
        assertEquals("Turn right onto North McDowell Street", instructions(r)[1])
    }

    @Test
    fun `unnamed roads drop the road and are flagged`() {
        val r = route {
            m(START, "Main Street")
            m(LEFT, miles = 1.0)
            m(DESTINATION)
        }
        val steps = StepSimplifier.simplify(r)
        assertEquals("Turn left", steps[1].instruction)
        assertEquals(listOf(false, true, false), steps.map { it.unnamed })
    }

    @Test
    fun `unknown maneuver types fall back to Valhalla's text`() {
        val r = route {
            m(START, "Main Street")
            m(UNKNOWN)
            m(DESTINATION)
        }
        assertEquals("valhalla text 1", instructions(r)[1])
    }
}
