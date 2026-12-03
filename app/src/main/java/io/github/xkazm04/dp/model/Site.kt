package io.github.xkazm04.dp.model

import io.github.xkazm04.dp.contract.bake.Dependency
import io.github.xkazm04.dp.contract.bake.Feature
import io.github.xkazm04.dp.contract.bake.Reading
import io.github.xkazm04.dp.contract.bake.TourStep
import io.github.xkazm04.dp.contract.bake.LedgerEntry
import io.github.xkazm04.dp.contract.bake.Pack
import io.github.xkazm04.dp.contract.bake.RoomPlan
import io.github.xkazm04.dp.contract.bake.Lens
import io.github.xkazm04.dp.contract.bake.NightEvent
import io.github.xkazm04.dp.contract.bake.Snapshot
import io.github.xkazm04.dp.contract.morning.CardKind
import io.github.xkazm04.dp.contract.morning.MorningCard
import io.github.xkazm04.dp.contract.plan.PlanBay
import io.github.xkazm04.dp.contract.plan.PlanRoom
import io.github.xkazm04.dp.contract.plan.PlanTile
import io.github.xkazm04.dp.contract.plan.PlanTileHealthValue as Health
import io.github.xkazm04.dp.contract.plan.PlanWing
import io.github.xkazm04.dp.contract.scan.Proposal
import io.github.xkazm04.dp.contract.scan.ProposalStatus
import io.github.xkazm04.dp.data.KettleBundle

/**
 * What you said to a decision. Approve and Decline are final. Defer sends it to the back of the queue; Hold parks it out
 * of the queue, leaving the finding open. Only an approval clears trouble.
 */
enum class Verdict {
    APPROVED, DECLINED, DEFERRED, HELD;

    /** Whether the decision has left the queue for good. */
    val settled: Boolean get() = this != DEFERRED
}

/**
 * Lookups over the bundle. It indexes and counts; every reading and every rule result (what is in trouble, what an
 * approval clears, when the scan reaches a feature) comes from the bundle as tools/bake.mjs wrote it.
 */
class Site(val bundle: KettleBundle) {
    val plan = bundle.plan
    private val baked = bundle.baked

    val wings: List<PlanWing> = plan.wings.sortedBy { it.order }
    val rooms: List<PlanRoom> = plan.rooms.sortedWith(compareBy({ wingOrder(it.parentId) }, { it.order }))
    private val roomById = plan.rooms.associateBy { it.id }
    private val baysByRoom: Map<String, List<PlanBay>> = plan.bays.groupBy { it.parentId }.mapValues { (_, v) -> v.sortedBy { it.order } }
    private val tilesByBay: Map<String, List<PlanTile>> = plan.tiles.groupBy { it.parentId }.mapValues { (_, v) -> v.sortedBy { it.order } }
    private val roomOfBay = plan.bays.associate { it.id to it.parentId }
    private val tileById = plan.tiles.associateBy { it.id }

    /** The extent of the whole site in plan units. */
    val width: Double = plan.wings.maxOf { it.box.x + it.box.w }
    val depth: Double = plan.wings.maxOf { it.box.y + it.box.h }

    private fun wingOrder(id: String) = plan.wings.firstOrNull { it.id == id }?.order ?: Int.MAX_VALUE

    /** The lenses in lens-bar order, General first. */
    val lenses: List<Lens> = baked.lenses
    private val lensById = lenses.associateBy { it.id }
    fun lens(id: String): Lens = lensById[id] ?: lenses.first()

    fun room(id: String): PlanRoom? = roomById[id]
    fun wing(id: String): PlanWing? = plan.wings.firstOrNull { it.id == id }
    fun bays(roomId: String): List<PlanBay> = baysByRoom[roomId].orEmpty()
    fun tiles(bayId: String): List<PlanTile> = tilesByBay[bayId].orEmpty()
    fun tilesInRoom(roomId: String): List<PlanTile> = bays(roomId).flatMap { tiles(it.id) }
    fun tile(id: String): PlanTile? = tileById[id]
    fun roomOfTile(tileId: String): String? = tileById[tileId]?.let { roomOfBay[it.parentId] }
    fun bayOfTile(tileId: String): PlanBay? = tileById[tileId]?.let { t -> plan.bays.firstOrNull { it.id == t.parentId } }
    fun wingOfRoom(roomId: String): String? = roomById[roomId]?.parentId
    fun roomsIn(wingId: String): List<PlanRoom> = rooms.filter { it.parentId == wingId }

    /** A feature's reading under a lens: today's, or as of the past snapshot [at]. */
    fun health(tile: PlanTile, lens: String, at: Snapshot? = null): Health =
        at?.readings?.get(tile.id)?.get(lens)?.let { Health.valueOf(it.name) }
            ?: if (lens == "general") tile.general else tile.health[lens] ?: Health.NA

    /** The past snapshots, newest first. */
    val snapshots: List<Snapshot> = baked.history.snapshots
    fun snapshot(id: String?): Snapshot? = id?.let { i -> snapshots.firstOrNull { it.id == i } }

    /** The swarm's night, in time order, and every proposal for the ledger. */
    val night: List<NightEvent> = baked.night
    val ledger: List<LedgerEntry> = baked.ledger

    /** The night's packs, oldest first, as baked: each lens's fixes on one branch and how its items came out. */
    val packs: List<Pack> = baked.packs

    /** A room on its own sheet, as baked: its bays side by side and its features in a grid in each. */
    fun roomPlan(roomId: String): RoomPlan? = baked.roomPlans[roomId]

    /** The feature whose fixture a bay stands as on the whole-site table (baked: the bay's commonest kind). */
    fun bayGlyph(bayId: String): String? = baked.bayGlyphs[bayId]

    /** A feature's stage and scan position, as baked. */
    fun feature(id: String): Feature? = baked.features[id]

    /** Why a feature is in trouble under a lens, and what would clear it; null when it is not in trouble there. */
    fun reading(featureId: String, lens: String): Reading? = baked.readings[featureId]?.get(lens)

    /** What a feature needs, and what needs it. */
    fun depends(featureId: String): Dependency = baked.depends[featureId] ?: NO_DEPENDENCY

    /** The tour, as baked. */
    val tour: List<TourStep> = baked.tour

    /** Glim's lines, as baked. */
    val glim = baked.glim

    /** Under a lens, the features in trouble in the order the scan line reaches them. */
    fun replay(lens: String): List<String> = baked.replay[lens].orEmpty()

    /** Whether an approved decision has cleared the feature under the lens. */
    fun cleared(featureId: String, lens: String, decided: Map<String, Verdict>): Boolean =
        decided.any { (p, v) -> v == Verdict.APPROVED && baked.clears[p]?.let { it.feature == featureId && lens in it.lenses } == true }

    /**
     * The next feature in trouble under the lens after [current], in the baked walk (bad first, then watch), skipping
     * what an approval cleared. Wraps around; null when nothing is left.
     */
    fun nextInTrouble(lens: String, current: String?, decided: Map<String, Verdict>): String? {
        val walk = baked.walk[lens].orEmpty().filter { !cleared(it, lens, decided) }
        if (walk.isEmpty()) return null
        val i = walk.indexOf(current)
        return walk[(i + 1) % walk.size]
    }

    /** Whether the scan line, at [progress] (0 to 1), has reached the feature yet. */
    fun swept(featureId: String, progress: Float): Boolean = (baked.features[featureId]?.sweepAt ?: 1.0) <= progress

    /** Open findings: proposals the swarm raised that still wait for a decision. */
    val openFindings: List<Proposal> = bundle.scan.proposals.filter { it.status == ProposalStatus.PROPOSED }

    fun findingsIn(roomId: String, lens: String, decided: Map<String, Verdict>): List<Proposal> =
        openFindings.filter { p ->
            p.id !in decided && roomOfTile(p.feature) == roomId && (lens == "general" || p.lens == lens)
        }

    /**
     * Room height: the room's baked trouble list under the lens, less the features an approved decision cleared there.
     * Which features an approval clears, and under which lenses, is baked; this only counts.
     */
    fun trouble(roomId: String, lens: String, decided: Map<String, Verdict>, scanned: Float = 1f, at: Snapshot? = null): Int {
        // The past is as it was: no decision of today and no scan replay change it.
        if (at != null) return at.trouble[lens]?.get(roomId)?.size ?: 0
        val list = baked.trouble[lens]?.get(roomId).orEmpty().let { l -> if (scanned >= 1f) l else l.filter { swept(it, scanned) } }
        if (decided.isEmpty()) return list.size
        val cleared = decided.filterValues { it == Verdict.APPROVED }.keys
            .mapNotNull { baked.clears[it] }
            .filter { lens in it.lenses }
            .map { it.feature }
            .toSet()
        return list.count { it !in cleared }
    }

    /** The height of the tallest room over every lens, as baked. */
    val maxTrouble: Int = baked.maxTrouble

    /** The decisions of the morning deck, in deck order. */
    val decisionCards: List<MorningCard> = bundle.morning.cards.filter { it.kind == CardKind.DECISION && it.decision != null }

    fun roomOfCard(card: MorningCard): String? = card.place?.target?.id?.let { roomOfTile(it) ?: room(it)?.id }

    /** The feature a card is about, when it names one. */
    fun featureOfCard(card: MorningCard): String? = card.place?.target?.id?.takeIf { tile(it) != null }

    /**
     * The decisions still in the queue, in the order they come up: deck order, except that deferred ones go to the back
     * in the order they were deferred. Approved, declined and held ones have left.
     */
    fun queue(decided: Map<String, Verdict>, deferred: List<String>): List<MorningCard> =
        decisionCards.filter { decided[it.decision!!.proposal]?.settled != true }
            .sortedBy { deferred.indexOf(it.decision!!.proposal) }

    /**
     * Today's decisions with [proposal] approved on top: the after-state a preview counts and draws. It only adds an
     * entry to a new map; the map handed in is never written.
     */
    fun previewing(decided: Map<String, Verdict>, proposal: String): Map<String, Verdict> = decided + (proposal to Verdict.APPROVED)

    /**
     * What approving [proposal] would change, given today's [decided]: every room and lens whose trouble count moves,
     * the site totals before and after per lens, the lenses where the feature stays in trouble, and what needs it. It is
     * [trouble] counted twice, for [decided] and for [previewing], so a feature an earlier approval already cleared is
     * not counted again. Which features a decision clears is the bake's answer; null when it baked none.
     */
    fun impact(proposal: String, decided: Map<String, Verdict>): Impact? {
        val clear = baked.clears[proposal] ?: return null
        val after = previewing(decided, proposal)
        val rows = lenses.flatMap { l ->
            rooms.mapNotNull { r ->
                val b = trouble(r.id, l.id, decided)
                val a = trouble(r.id, l.id, after)
                if (a == b) null else ImpactRow(r.id, l.id, b, a)
            }
        }
        val room = roomOfTile(clear.feature)
        return Impact(
            proposal = proposal,
            feature = clear.feature,
            clears = clear.lenses,
            rows = rows,
            siteBefore = lenses.associate { l -> l.id to rooms.sumOf { trouble(it.id, l.id, decided) } },
            siteAfter = lenses.associate { l -> l.id to rooms.sumOf { trouble(it.id, l.id, after) } },
            stillIn = lenses.map { it.id }.filter { l ->
                room?.let { baked.trouble[l]?.get(it) }.orEmpty().contains(clear.feature) && !cleared(clear.feature, l, after)
            },
            neededBy = depends(clear.feature).by,
        )
    }

    private companion object {
        val NO_DEPENDENCY = Dependency(on = emptyList(), by = emptyList())
    }
}

/** One room under one lens whose trouble count an approval would move. */
data class ImpactRow(val room: String, val lens: String, val before: Int, val after: Int)

/**
 * What an approval would change, counted from the bake: the [feature] it clears and the lenses it [clears] there, each
 * room and lens whose count moves ([rows]), the site totals per lens before and after, the lenses where the feature
 * stays in trouble ([stillIn]) and the features that need it ([neededBy]).
 */
data class Impact(
    val proposal: String,
    val feature: String,
    val clears: List<String>,
    val rows: List<ImpactRow>,
    val siteBefore: Map<String, Int>,
    val siteAfter: Map<String, Int>,
    val stillIn: List<String>,
    val neededBy: List<String>,
)
