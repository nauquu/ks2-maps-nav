package com.nauquu.ks2nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NavParserTest {
    @Test
    fun vietnameseTurn() {
        val cue = NavParser.parse("200 m", "Rẽ trái vào Nguyễn Trãi", null, null)!!
        assertEquals("<- 200m · Nguyễn Trãi", cue.contact)
        assertEquals(200, cue.distanceM)
        assertEquals("Nguyễn Trãi", cue.street)
    }

    @Test
    fun englishTurnKm() {
        val cue = NavParser.parse("1.2 km", "Turn right onto Le Loi", null, null)!!
        assertEquals("-> 1.2km · Le Loi", cue.contact)
        assertEquals(1200, cue.distanceM)
    }

    @Test
    fun etaInDetail() {
        val cue = NavParser.parse("300 m", "Rẽ phải vào Lê Lợi", "12 phút · 3,2 km · 11:45", null)!!
        assertEquals("-> 300m · Lê Lợi", cue.contact)
        assertEquals(true, cue.text.contains("còn 12 phút"))
        assertEquals(true, cue.text.contains("đến 11:45"))
    }

    @Test
    fun nonNavIgnored() {
        assertNull(NavParser.parse("Google Maps", "Khám phá quán ăn gần bạn", null, null))
        assertNull(NavParser.parse(null, null, null, null))
    }
}
