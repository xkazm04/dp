package io.github.xkazm04.dp.model

import io.github.xkazm04.dp.contract.bake.Change
import io.github.xkazm04.dp.contract.bake.FeatureStage
import io.github.xkazm04.dp.contract.bake.Snapshot
import io.github.xkazm04.dp.contract.plan.PlanTile
import io.github.xkazm04.dp.contract.plan.PlanTileHealthValue as Health

/**
 * How a feature's footprint is filled: by its stage, the same under every lens. Live is solid; flagged fills its rollout
 * share; in development is hatched (its progress shows as a bar); in review cross-hatched; ideas, specified and
 * deprecated features stay empty (deprecated ones are crossed out, see [FeatureMark.crossed]).
 */
enum class Fill { NONE, SOLID, PARTIAL, HATCH, CROSS_HATCH }

/**
 * What one feature's mark means, for every renderer that draws it (the sheet, the table's paper): the stage [fill] and
 * its [share] (rollout for flagged, progress for in development, 1 for solid), a [dashed] outline for what is not built,
 * a [crossed] footprint for what is deprecated, the [health] mark as far as the scan has read it, the [change]
 * since the baseline or under a previewed approval (+1 better, -1 worse, 0 neither) and whether the lens [faded] it (it cannot read the feature at all).
 */
data class FeatureMark(
    val fill: Fill,
    val share: Float,
    val dashed: Boolean,
    val crossed: Boolean,
    val health: Health,
    val change: Int,
    val faded: Boolean,
)

/**
 * What the plan shows: the lens; the readings of a past snapshot ([shown]) or of today (null); how far a running scan
 * has revealed them; in baseline compare, what got better or worse since the baseline ([since]); today's [decided]
 * verdicts; and a [preview] of one approval not yet made, which counts and marks the after-state of today. A past
 * snapshot is shown as it was, so a preview does not draw over it.
 */
class Look(
    val site: Site,
    val lens: String,
    val shown: Snapshot?,
    val revealed: Float,
    since: Change?,
    val decided: Map<String, Verdict> = emptyMap(),
    preview: String? = null,
) {
    private val better = since?.better?.toSet().orEmpty()
    private val worse = since?.worse?.toSet().orEmpty()

    /** The approval previewed, or null; never over the past. */
    val preview: String? = preview.takeIf { shown == null }

    /** The verdicts the plan counts with: today's, plus the previewed approval. */
    val counted: Map<String, Verdict> = this.preview?.let { site.previewing(decided, it) } ?: decided

    /** A room's trouble under the lens as the plan shows it, the previewed approval counted. */
    fun trouble(roomId: String): Int = site.trouble(roomId, lens, counted, revealed, shown)

    /** Under a preview, the room's trouble before the previewed approval; null when nothing is previewed. */
    fun troubleBefore(roomId: String): Int? = preview?.let { site.trouble(roomId, lens, decided, revealed, shown) }

    /** Whether the previewed approval clears the feature under the lens (and no verdict of today already has). */
    fun previewClears(id: String) = preview != null && site.cleared(id, lens, counted) && !site.cleared(id, lens, decided)

    /** Whether the scan line has reached the feature, so its reading may show. */
    fun read(t: PlanTile) = site.swept(t.id, revealed)
    fun health(t: PlanTile): Health = if (read(t)) site.health(t, lens, shown) else Health.UNMEASURED
    fun change(id: String): Int = if (id in better || previewClears(id)) 1 else if (id in worse) -1 else 0

    fun mark(t: PlanTile): FeatureMark {
        val f = site.feature(t.id)
        val h = health(t)
        val (fill, share) = when (f?.stage) {
            FeatureStage.LIVE, null -> Fill.SOLID to 1f
            FeatureStage.FLAGGED -> Fill.PARTIAL to (f.rollout ?: 50) / 100f
            FeatureStage.IN_DEV -> Fill.HATCH to (f.progress ?: 0) / 100f
            FeatureStage.IN_REVIEW -> Fill.CROSS_HATCH to 0f
            FeatureStage.IDEA, FeatureStage.SPECIFIED, FeatureStage.DEPRECATED -> Fill.NONE to 0f
        }
        return FeatureMark(
            fill = fill,
            share = share,
            dashed = f?.stage == FeatureStage.IDEA || f?.stage == FeatureStage.SPECIFIED,
            crossed = f?.stage == FeatureStage.DEPRECATED,
            health = h,
            change = change(t.id),
            faded = h == Health.NA && lens != "general",
        )
    }
}

/**
 * Scan progress quantised to what it reveals: the number of features the line has crossed at [revealed]. Two progress
 * values with the same key reveal the same features, so a drawing that follows the scan need redraw only when the key
 * changes (once per crossed feature, never once per frame).
 */
fun paperKey(site: Site, revealed: Float): Int = site.plan.tiles.count { site.swept(it.id, revealed) }

/**
 * How a feature's cell stands on the table: [level] is the reading its height shows (bad tallest, then watch, then
 * good; unmeasured and not applicable lie flat), as far as the scan has read it, with what today's approvals cleared
 * standing as good; [ghost] when the previewed approval would clear it, so the table marks where it would drop to.
 */
data class Cell(val level: Health, val ghost: Boolean)

fun Look.cell(t: PlanTile): Cell {
    val h = health(t)
    val troubled = h == Health.BAD || h == Health.WATCH
    val level = if (troubled && shown == null && site.cleared(t.id, lens, decided)) Health.GOOD else h
    return Cell(level, level != Health.GOOD && troubled && previewClears(t.id))
}
