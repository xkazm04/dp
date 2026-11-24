package io.github.xkazm04.dp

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
        val tallest = site.lenses.map { l -> site.rooms.maxBy { site.trouble(it.id, l.id, emptyMap()) }.id }.toSet()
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
    fun deferGoesToTheBackAndHoldLeavesTheQueue() {
        val (a, b, c) = site.decisionCards.map { it.decision!!.proposal }
        assertEquals(listOf(a, b, c), site.queue(emptyMap(), emptyList()).map { it.decision!!.proposal })
        val deferredA = site.queue(mapOf(a to Verdict.DEFERRED), listOf(a)).map { it.decision!!.proposal }
        assertEquals("a deferred decision comes up last", listOf(b, c, a), deferredA)
        val held = site.queue(mapOf(b to Verdict.HELD), emptyList()).map { it.decision!!.proposal }
        assertEquals("a held decision leaves the queue", listOf(a, c), held)
        val room = site.roomOfCard(site.decisionCards[1])!!
        assertEquals("holding clears nothing", site.trouble(room, "general", emptyMap()), site.trouble(room, "general", mapOf(b to Verdict.HELD)))
    }

    @Test
    fun nextInTroubleWalksBadFirstAndSkipsWhatWasCleared() {
        val first = site.nextInTrouble("security", null, emptyMap())!!
        assertEquals("the walk starts with a bad feature", "BAD", site.reading(first, "security")!!.health.name)
        var at: String? = null
        val seen = mutableSetOf<String>()
        repeat(site.bundle.baked.walk["security"]!!.size) { at = site.nextInTrouble("security", at, emptyMap()); seen += at!! }
        assertEquals("the walk visits every feature in trouble once", site.bundle.baked.walk["security"]!!.toSet(), seen)
        val card = site.decisionCards.first()
        val cleared = site.featureOfCard(card)!!
        val decided = mapOf(card.decision!!.proposal to Verdict.APPROVED)
        var walk: String? = null
        repeat(seen.size) { walk = site.nextInTrouble("security", walk, decided); assertTrue("$cleared was cleared", walk != cleared) }
    }

    @Test
    fun theReplayRevealsTroubleBehindTheLine() {
        val total = site.rooms.sumOf { site.trouble(it.id, "security", emptyMap()) }
        assertEquals("nothing before the line moves", 0, site.rooms.sumOf { site.trouble(it.id, "security", emptyMap(), 0f) })
        val half = site.rooms.sumOf { site.trouble(it.id, "security", emptyMap(), 0.5f) }
        assertTrue("part of it halfway ($half of $total)", half in 1 until total)
    }

    @Test
    fun thePastReadsAsItWasAndTodaysDecisionsDoNotTouchIt() {
        val snap = site.snapshots.last()
        val (fid, byLens) = snap.readings.entries.first()
        val tile = site.tile(fid)!!
        val (lens, then) = byLens.entries.first { it.key != "general" }
        assertEquals("$fid read $then under $lens then", then.name, site.health(tile, lens, snap).name)
        assertTrue("and reads differently today", site.health(tile, lens).name != then.name)
        val total = site.rooms.sumOf { site.trouble(it.id, "general", emptyMap(), at = snap) }
        val card = site.decisionCards.first()
        val approved = mapOf(card.decision!!.proposal to Verdict.APPROVED)
        assertEquals("an approval today changes no past count", total, site.rooms.sumOf { site.trouble(it.id, "general", approved, at = snap) })
        val today = site.rooms.sumOf { site.trouble(it.id, "general", emptyMap()) }
        val since = snap.since["general"]!!
        val leftTrouble = since.better.count { b -> site.rooms.none { site.bundle.baked.trouble["general"]!![it.id]!!.contains(b) } }
        val arrived = since.worse.count { w -> site.rooms.none { snap.trouble["general"]!![it.id]!!.contains(w) } }
        assertEquals("then - left + arrived = today", today, total - leftTrouble + arrived)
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
