package io.github.xkazm04.dp.model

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

/** A lens the entry offers: General plus three that read differently at a glance. */
data class Lens(val id: String, val label: String, val short: String)

val LENSES =
    listOf(
        Lens("general", "General", "G"),
        Lens("security", "Security", "S"),
        Lens("development", "Development", "D"),
        Lens("design", "Design", "Ds"),
    )

enum class Verdict { APPROVED, DECLINED }

/** Lookups over the bundled plan. Indexes only: every reading comes from the bundle as computed on the desk. */
class Site(val bundle: KettleBundle) {
    val plan = bundle.plan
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

    fun room(id: String): PlanRoom? = roomById[id]
    fun wing(id: String): PlanWing? = plan.wings.firstOrNull { it.id == id }
    fun bays(roomId: String): List<PlanBay> = baysByRoom[roomId].orEmpty()
    fun tiles(bayId: String): List<PlanTile> = tilesByBay[bayId].orEmpty()
    fun tilesInRoom(roomId: String): List<PlanTile> = bays(roomId).flatMap { tiles(it.id) }
    fun tile(id: String): PlanTile? = tileById[id]
    fun roomOfTile(tileId: String): String? = tileById[tileId]?.let { roomOfBay[it.parentId] }

    fun health(tile: PlanTile, lens: String): Health = if (lens == "general") tile.general else tile.health[lens] ?: Health.NA

    /** Open findings: proposals the swarm raised that still wait for a decision. */
    val openFindings: List<Proposal> = bundle.scan.proposals.filter { it.status == ProposalStatus.PROPOSED }

    fun findingsIn(roomId: String, lens: String, decided: Map<String, Verdict>): List<Proposal> =
        openFindings.filter { p ->
            p.id !in decided && roomOfTile(p.feature) == roomId && (lens == "general" || p.lens == lens)
        }

    /**
     * Room height on the table: the features in trouble (bad or watch) under the lens. A feature with an approved
     * decision is in hand and no longer counts, so approving lowers the room.
     */
    fun trouble(roomId: String, lens: String, decided: Map<String, Verdict>): Int {
        val inHand = decided.filterValues { it == Verdict.APPROVED }.keys
            .mapNotNull { id -> openFindings.firstOrNull { it.id == id } }
            .filter { lens == "general" || it.lens == lens }
            .map { it.feature }
            .toSet()
        return tilesInRoom(roomId).count { t -> t.id !in inHand && health(t, lens).let { it == Health.BAD || it == Health.WATCH } }
    }

    val maxTrouble: Int by lazy { LENSES.maxOf { l -> rooms.maxOf { trouble(it.id, l.id, emptyMap()) } }.coerceAtLeast(1) }

    /** The decisions of the morning deck, in deck order. */
    val decisionCards: List<MorningCard> = bundle.morning.cards.filter { it.kind == CardKind.DECISION && it.decision != null }

    fun roomOfCard(card: MorningCard): String? = card.place?.target?.id?.let { roomOfTile(it) ?: room(it)?.id }
}
