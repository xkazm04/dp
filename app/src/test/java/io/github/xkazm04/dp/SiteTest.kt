package io.github.xkazm04.dp

import io.github.xkazm04.dp.model.LENSES
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteTest {
    private val site = Site(BundleContractTest.loadKettle())

    @Test
    fun roomsFollowWingOrder() {
        val wingOrder = site.rooms.map { r -> site.wing(r.parentId)!!.order }
        assertEquals(wingOrder.sorted(), wingOrder)
    }

    @Test
    fun everyTileHasARoom() {
        site.plan.tiles.forEach { assertNotNull("${it.id} has no room", site.roomOfTile(it.id)) }
    }

    @Test
    fun lensesChangeTheAnswer() {
        // The table must change an answer: the tallest room differs between at least two lenses.
        val tallest = LENSES.map { l -> site.rooms.maxBy { site.trouble(it.id, l.id, emptyMap()) }.id }.toSet()
        assertTrue("one tallest room for every lens: $tallest", tallest.size > 1)
    }

    @Test
    fun approvingTheFirstDecisionLowersItsRoom() {
        val card = site.decisionCards.first()
        val room = site.roomOfCard(card)!!
        val proposal = site.openFindings.first { it.id == card.decision!!.proposal }
        val lens = proposal.lens
        val before = site.trouble(room, lens, emptyMap())
        val after = site.trouble(room, lens, mapOf(proposal.id to Verdict.APPROVED))
        assertTrue("approving ${proposal.id} should lower $room under $lens ($before -> $after)", after < before)
        assertEquals("a decline changes no height", before, site.trouble(room, lens, mapOf(proposal.id to Verdict.DECLINED)))
    }

    @Test
    fun decidedFindingsLeaveThePins() {
        val card = site.decisionCards.first()
        val room = site.roomOfCard(card)!!
        val id = card.decision!!.proposal
        assertTrue(site.findingsIn(room, "general", emptyMap()).any { it.id == id })
        assertTrue(site.findingsIn(room, "general", mapOf(id to Verdict.DECLINED)).none { it.id == id })
    }
}
