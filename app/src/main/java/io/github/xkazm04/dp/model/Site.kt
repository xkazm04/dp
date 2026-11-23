package io.github.xkazm04.dp.model

import io.github.xkazm04.dp.contract.bake.Feature
import io.github.xkazm04.dp.contract.bake.Lens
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

enum class Verdict { APPROVED, DECLINED }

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

    fun health(tile: PlanTile, lens: String): Health = if (lens == "general") tile.general else tile.health[lens] ?: Health.NA

    /** A feature's stage and scan position, as baked. */
    fun feature(id: String): Feature? = baked.features[id]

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
    fun trouble(roomId: String, lens: String, decided: Map<String, Verdict>): Int {
        val list = baked.trouble[lens]?.get(roomId).orEmpty()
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
}
