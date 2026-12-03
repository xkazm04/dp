package io.github.xkazm04.dp

import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.sheetOf
import io.github.xkazm04.dp.state.Focus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The drawing set's chrome: every place has a sheet number and a level, as a set of drawings would. */
class SheetTest {
    private val site = Site(BundleContractTest.loadKettle())

    @Test
    fun theSiteIsTheGeneralArrangement() {
        val s = sheetOf(site, null)
        assertEquals(0, s.level)
        assertEquals("G-001", s.number)
        assertEquals("${site.wings.size} WINGS  ·  ${site.rooms.size} ROOMS  ·  ${site.plan.tiles.size} FEATURES", s.holds)
    }

    @Test
    fun roomsNumberOnFromTheirWing() {
        val wing = site.wings.first()
        assertEquals("${wing.letter}-100", sheetOf(site, Focus(wing.id)).number)
        site.roomsIn(wing.id).forEachIndexed { i, r ->
            val s = sheetOf(site, Focus(wing.id, r.id))
            assertEquals(2, s.level)
            assertEquals("${wing.letter}-${101 + i}", s.number)
        }
    }

    @Test
    fun everyFeatureHasItsOwnSheetNumber() {
        val numbers = site.plan.tiles.map { t ->
            val room = site.roomOfTile(t.id)!!
            sheetOf(site, Focus(site.room(room)!!.parentId, room, t.id)).also { assertEquals(4, it.level) }.number
        }
        assertEquals("no two features share a sheet", numbers.size, numbers.toSet().size)
        assertTrue(numbers.all { Regex("""[A-Z]-1[0-9][0-9]/[0-9][0-9]""").matches(it) })
    }
}
