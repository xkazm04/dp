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
 * a [crossed] footprint for what is deprecated, the [health] mark as far as the scan has read it, the baseline [change]
 * (+1 better, -1 worse, 0 neither) and whether the lens [faded] it (it cannot read the feature at all).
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
 * has revealed them; and, in baseline compare, what got better or worse since the baseline ([since]).
 */
class Look(val site: Site, val lens: String, val shown: Snapshot?, val revealed: Float, since: Change?) {
    private val better = since?.better?.toSet().orEmpty()
    private val worse = since?.worse?.toSet().orEmpty()

    /** Whether the scan line has reached the feature, so its reading may show. */
    fun read(t: PlanTile) = site.swept(t.id, revealed)
    fun health(t: PlanTile): Health = if (read(t)) site.health(t, lens, shown) else Health.UNMEASURED
    fun change(id: String): Int = if (id in better) 1 else if (id in worse) -1 else 0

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
