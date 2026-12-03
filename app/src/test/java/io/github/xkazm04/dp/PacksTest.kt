package io.github.xkazm04.dp

import io.github.xkazm04.dp.model.Site
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The packs tray: every pack the swarm built overnight, its items counted from the proposals built on it. */
class PacksTest {
    private val bundle = BundleContractTest.loadKettle()
    private val site = Site(bundle)

    @Test
    fun everyPackIsOnTheTrayOldestFirst() {
        assertEquals(bundle.scan.packs.sortedBy { it.createdAt }.map { it.id }, site.packs.map { it.id })
    }

    @Test
    fun aPackCountsTheProposalsBuiltOnIt() {
        site.packs.forEach { k ->
            val built = bundle.scan.proposals.filter { it.packId == k.id }
            assertEquals(k.id, built.size, k.items)
            assertEquals(k.id, built.count { it.status.name == "DONE" }, k.done)
            assertTrue("${k.id}: no more outcomes than items", k.done + k.failed + k.rework <= k.items)
        }
    }

    @Test
    fun theFirstDesignPackCameOutThreeOfFive() {
        val k = site.packs.first { it.id == "k-des-1" }
        assertEquals(listOf(5, 3, 1, 1), listOf(k.items, k.done, k.failed, k.rework))
    }
}
