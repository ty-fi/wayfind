package org.wayfind.steps

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RoadNamesTest {
    @Test
    fun `normalizes route numbers`() {
        assertEquals("I-40 West", RoadNames.normalize("I 40 West"))
        assertEquals("I-95 North", RoadNames.normalize("I-95 N"))
        assertEquals("US-15 Business", RoadNames.normalize("US 15 Business"))
        assertEquals("NC-147", RoadNames.normalize("NC 147"))
        assertEquals("US-1", RoadNames.normalize("US 1"))
        assertEquals("South Roxboro Street", RoadNames.normalize(" South  Roxboro Street "))
        assertEquals("NE 5th Street", RoadNames.normalize("NE 5th Street"))
    }

    @Test
    fun `same road if any name matches, ignoring direction on route numbers`() {
        assertTrue(RoadNames.sameRoad(listOf("Capital Boulevard", "US 1"), listOf("US-1 North")))
        assertTrue(RoadNames.sameRoad(listOf("I 440 West", "I 40 West"), listOf("I 40")))
        assertFalse(RoadNames.sameRoad(listOf("Glenwood Avenue"), listOf("Wade Avenue")))
        assertFalse(RoadNames.sameRoad(emptyList(), listOf("Wade Avenue")))
    }

    @Test
    fun `adds direction from a matching sign`() {
        assertEquals("NC-147 North", RoadNames.withDirection("NC-147", listOf("NC 147 North")))
        assertEquals("NC-147", RoadNames.withDirection("NC-147", listOf("I 885 North")))
        assertEquals("Wade Avenue", RoadNames.withDirection("Wade Avenue", listOf("Wade Avenue North")))
    }

    @Test
    fun `classifies routes`() {
        assertEquals(RoadNames.RouteClass.INTERSTATE, RoadNames.routeClass("I 40 West"))
        assertEquals(RoadNames.RouteClass.US, RoadNames.routeClass("US 70"))
        assertEquals(RoadNames.RouteClass.STATE_OR_OTHER, RoadNames.routeClass("NC 50"))
        assertEquals(null, RoadNames.routeClass("Wade Avenue"))
    }
}
