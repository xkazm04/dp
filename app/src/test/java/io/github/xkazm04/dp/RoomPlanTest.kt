package io.github.xkazm04.dp

import io.github.xkazm04.dp.contract.bake.RoomBox
import io.github.xkazm04.dp.model.Site
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The room view's baked sheets: every feature of a room drawn once, inside its own bay, the bays side by side. */
class RoomPlanTest {
    private val site = Site(BundleContractTest.loadKettle())

    private fun inside(a: RoomBox, b: RoomBox) = a.x >= b.x && a.y >= b.y && a.x + a.w <= b.x + b.w && a.y + a.h <= b.y + b.h

    @Test
    fun everyRoomHasAPlanWithEachOfItsFeaturesOnce() {
        site.rooms.forEach { room ->
            val plan = site.roomPlan(room.id)
            assertNotNull(room.id, plan)
            plan!!
            assertEquals(room.id, site.tilesInRoom(room.id).map { it.id }.sorted(), plan.tiles.map { it.id }.sorted())
            assertEquals(room.id, site.bays(room.id).map { it.id }, plan.bays.map { it.id })
        }
    }

    @Test
    fun aFeatureSitsInsideItsOwnBay() {
        site.rooms.forEach { room ->
            val plan = site.roomPlan(room.id)!!
            val bayBox = plan.bays.associate { it.id to it.box }
            plan.tiles.forEach { t -> assertTrue("${t.id} is inside its bay", inside(t.box, bayBox.getValue(site.tile(t.id)!!.parentId))) }
        }
    }

    @Test
    fun baysStandSideBySideWithinTheSheet() {
        site.rooms.forEach { room ->
            val plan = site.roomPlan(room.id)!!
            plan.bays.zipWithNext().forEach { (a, b) -> assertTrue("${room.id}: ${a.id} ends before ${b.id}", a.box.x + a.box.w <= b.box.x) }
            plan.bays.forEach { assertTrue(inside(it.box, RoomBox(0.0, 0.0, plan.width, plan.height))) }
        }
    }
}
