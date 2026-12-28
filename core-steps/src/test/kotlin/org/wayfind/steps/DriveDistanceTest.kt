package org.wayfind.steps

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.wayfind.model.DistanceUnits.KILOMETERS
import org.wayfind.model.DistanceUnits.MILES

class DriveDistanceTest {
    private fun mi(miles: Double) = DriveDistance.label(miles * 1609.344, MILES)

    @Test
    fun `under two miles rounds to the nearest quarter`() {
        assertEquals("In ¼ mi", mi(0.20)!!.text)
        assertEquals("In ¼ mi", mi(0.26)!!.text)
        assertEquals("In ½ mi", mi(0.40)!!.text)
        assertEquals("In ¾ mi", mi(0.87)!!.text)
        assertEquals("In 1 mi", mi(1.10)!!.text)
        assertEquals("In 1½ mi", mi(1.40)!!.text)
        assertEquals("In 1¾ mi", mi(1.80)!!.text)
        assertEquals("In 2 mi", mi(1.95)!!.text)
    }

    @Test
    fun `two miles and up rounds to the nearest mile`() {
        assertEquals("In 2 mi", mi(2.40)!!.text)
        assertEquals("In 3 mi", mi(2.60)!!.text)
        assertEquals("In 6 mi", mi(6.25)!!.text)
        assertEquals("In 9 mi", mi(9.20)!!.text)
    }

    @Test
    fun `nothing shown when it rounds to zero`() {
        assertNull(mi(0.0027))
        assertNull(mi(0.12))
    }

    @Test
    fun `spoken forms`() {
        assertEquals("In a quarter mile", mi(0.26)!!.spoken)
        assertEquals("In half a mile", mi(0.5)!!.spoken)
        assertEquals("In three quarters of a mile", mi(0.8)!!.spoken)
        assertEquals("In 1 mile", mi(1.0)!!.spoken)
        assertEquals("In 1 and a half miles", mi(1.5)!!.spoken)
        assertEquals("In 6 miles", mi(6.25)!!.spoken)
        assertEquals("In 1¾ mi", mi(1.75)!!.text)
        assertEquals("In 1 and three quarter miles", mi(1.75)!!.spoken)
        assertEquals("In 6 miles, take exit 279B onto I-885 North",
            DriveDistance.spokenInstruction(mi(6.25), "Take exit 279B onto I-885 North"))
        assertEquals("Head east", DriveDistance.spokenInstruction(null, "Head east"))
    }

    @Test
    fun `kilometers use the same rule`() {
        assertEquals("In 1½ km", DriveDistance.label(1400.0, KILOMETERS)!!.text)
        assertEquals("In 7 km", DriveDistance.label(6800.0, KILOMETERS)!!.text)
    }
}
