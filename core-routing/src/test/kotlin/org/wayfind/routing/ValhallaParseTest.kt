package org.wayfind.routing

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.wayfind.model.DistanceUnits
import org.wayfind.model.ManeuverType

class ValhallaParseTest {
    private val sample = """
        {"trip":{"units":"miles","summary":{"length":1.5,"time":180.0},
         "legs":[{"shape":"_p~iF~ps|U_ulLnnqC","maneuvers":[
           {"type":1,"instruction":"Drive north on Glenwood Avenue.","street_names":["Glenwood Avenue"],
            "length":0.3,"time":40,"begin_shape_index":0,"end_shape_index":1,"some_new_field":true},
           {"type":20,"instruction":"Take exit 293.","length":1.2,"time":140,"begin_shape_index":1,"end_shape_index":1,
            "sign":{"exit_number_elements":[{"text":"293"}],"exit_toward_elements":[{"text":"Durham","consecutive_count":1}]}},
           {"type":99,"begin_shape_index":1,"end_shape_index":1}
         ]}]}}
    """.trimIndent()

    @Test
    fun `parses maneuvers, signs, and unknown types`() {
        val route = parseValhallaRoute(sample)
        assertEquals(DistanceUnits.MILES, route.units)
        assertEquals(2, route.shape.size)
        assertEquals(1.5, route.length)

        val (start, exit, unknown) = route.maneuvers
        assertEquals(ManeuverType.START, start.type)
        assertEquals(listOf("Glenwood Avenue"), start.streetNames)
        assertNull(start.sign)

        assertEquals(ManeuverType.EXIT_RIGHT, exit.type)
        assertEquals(listOf("293"), exit.sign!!.exitNumbers)
        assertEquals(listOf("Durham"), exit.sign!!.exitTowards)

        assertEquals(ManeuverType.UNKNOWN, unknown.type)
    }

    @Test
    fun `request uses heading only when given`() {
        val a = org.wayfind.model.LatLng(1.0, 2.0)
        val b = org.wayfind.model.LatLng(3.0, 4.0)
        val plain = StadiaRoutingClient.buildRequest(a, b, DistanceUnits.MILES, "en-US", null, null).toString()
        val moving = StadiaRoutingClient.buildRequest(a, b, DistanceUnits.MILES, "en-US", StartHeading(90), null).toString()
        assert("heading" !in plain)
        assert("\"heading\":90" in moving && "\"heading_tolerance\":45" in moving)
    }
}
