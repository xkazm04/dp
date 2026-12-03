package io.github.xkazm04.dp.model

import io.github.xkazm04.dp.state.Focus

/**
 * Where you are, as a drawing set names it: the [level] (0 site, 1 wing, 2 room, 3 bay, 4 feature; a feature sheet has
 * passed through its bay), the sheet's [number] and [title], and what the sheet holds ([holds], e.g. "3 ROOMS · 30
 * FEATURES"). Numbers follow the set's order: G-001 for the general arrangement, then a wing's letter with 100, its
 * rooms 101 on in their order, and a feature after a slash, two digits in its room's order.
 */
data class Sheet(val level: Int, val number: String, val title: String, val holds: String)

fun sheetOf(site: Site, focus: Focus?): Sheet {
    if (focus == null) {
        val features = site.plan.tiles.size
        return Sheet(0, "G-001", "GENERAL ARRANGEMENT", "${site.wings.size} WINGS  ·  ${site.rooms.size} ROOMS  ·  $features FEATURES")
    }
    val wing = site.wing(focus.wingId)
    val letter = wing?.letter ?: "?"
    val rooms = site.roomsIn(focus.wingId)
    val roomId = focus.roomId
    if (roomId == null) {
        val features = rooms.sumOf { site.tilesInRoom(it.id).size }
        return Sheet(1, "$letter-100", "WING $letter  ·  ${wing?.name?.uppercase()}", "${rooms.size} ROOMS  ·  $features FEATURES")
    }
    val room = site.room(roomId)
    val roomNo = "$letter-${101 + rooms.indexOfFirst { it.id == roomId }.coerceAtLeast(0)}"
    val tiles = site.tilesInRoom(roomId)
    val tileId = focus.tileId
    if (tileId == null) {
        return Sheet(2, roomNo, "ROOM PLAN  ·  ${room?.name?.uppercase()}", "${site.bays(roomId).size} BAYS  ·  ${tiles.size} FEATURES")
    }
    val k = tiles.indexOfFirst { it.id == tileId }.coerceAtLeast(0) + 1
    val bay = site.bayOfTile(tileId)?.name?.uppercase()
    return Sheet(4, "$roomNo/${k.toString().padStart(2, '0')}", "FEATURE SHEET  ·  ${site.tile(tileId)?.name?.uppercase()}", listOfNotNull(bay?.let { "BAY $it" }, room?.name?.uppercase()).joinToString("  ·  "))
}

/** The levels of the set, as the level strip names them. */
val LEVELS = listOf("SITE", "WING", "ROOM", "BAY", "FEATURE")
