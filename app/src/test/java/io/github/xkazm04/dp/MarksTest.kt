package io.github.xkazm04.dp

import io.github.xkazm04.dp.contract.bake.FeatureStage
import io.github.xkazm04.dp.contract.plan.PlanTileHealthValue as Health
import io.github.xkazm04.dp.data.KettleBundle
import io.github.xkazm04.dp.model.Fill
import io.github.xkazm04.dp.model.Look
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.cell
import io.github.xkazm04.dp.model.paperKey
import io.github.xkazm04.dp.ui.table.Paper
import io.github.xkazm04.dp.ui.table.paperMarks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One model of what a feature mark means, shared by the sheet and the table's paper. */
class MarksTest {
    private val bundle = BundleContractTest.loadKettle()
    private val site = Site(bundle)
    private val tiles = site.plan.tiles
    private fun stage(id: String) = site.feature(id)?.stage
    private fun withStage(s: FeatureStage) = tiles.filter { stage(it.id) == s }.also { assertTrue("the sample holds a $s feature", it.isNotEmpty()) }
    private fun today(lens: String, revealed: Float = 1f) = Look(site, lens, null, revealed, null)

    @Test
    fun inReviewIsCrossHatchedAndInDevIsHatchedToItsProgress() {
        val look = today("general")
        withStage(FeatureStage.IN_REVIEW).forEach { assertEquals(it.id, Fill.CROSS_HATCH, look.mark(it).fill) }
        withStage(FeatureStage.IN_DEV).forEach { t ->
            val m = look.mark(t)
            assertEquals(t.id, Fill.HATCH, m.fill)
            assertEquals(t.id, (site.feature(t.id)!!.progress ?: 0) / 100f, m.share, 1e-6f)
        }
    }

    @Test
    fun flaggedFillsItsRolloutShare() {
        val look = today("general")
        withStage(FeatureStage.FLAGGED).forEach { t ->
            val m = look.mark(t)
            assertEquals(t.id, Fill.PARTIAL, m.fill)
            assertEquals(t.id, site.feature(t.id)!!.rollout!! / 100f, m.share, 1e-6f)
        }
    }

    @Test
    fun liveIsSolid() {
        val look = today("general")
        withStage(FeatureStage.LIVE).forEach { assertEquals(it.id, Fill.SOLID, look.mark(it).fill) }
    }

    @Test
    fun nothingReadsBeforeTheScanAndEverythingReadsAfterIt() {
        site.lenses.forEach { l ->
            val before = today(l.id, revealed = 0f)
            val after = today(l.id, revealed = 1f)
            tiles.forEach { t ->
                assertEquals("${t.id} under ${l.id} before the scan", Health.UNMEASURED, before.mark(t).health)
                assertEquals("${t.id} under ${l.id} after the scan", site.health(t, l.id, null), after.mark(t).health)
            }
        }
    }

    @Test
    fun halfwayTheScanHidesExactlyWhatItHasNotReached() {
        val look = today("security", revealed = 0.5f)
        var hidden = 0
        tiles.forEach { t ->
            val ahead = site.feature(t.id)!!.sweepAt > 0.5
            val h = look.mark(t).health
            if (ahead) { hidden++; assertEquals("${t.id} is ahead of the line", Health.UNMEASURED, h) }
            else assertEquals("${t.id} is behind the line", site.health(t, "security", null), h)
        }
        assertTrue("the line is mid-site: some hidden, some read", hidden in 1 until tiles.size)
    }

    @Test
    fun compareMarksWhatGotBetterAndWorse() {
        val since = site.snapshots.last().since["security"]!!
        assertTrue("the baseline changed something", since.better.isNotEmpty() && since.worse.isNotEmpty())
        val look = Look(site, "security", null, 1f, since)
        tiles.forEach { t ->
            val want = when (t.id) { in since.better -> 1; in since.worse -> -1; else -> 0 }
            assertEquals(t.id, want, look.mark(t).change)
        }
    }

    @Test
    fun aLensFadesWhatItCannotRead() {
        val security = today("security")
        tiles.forEach { t -> assertEquals(t.id, site.health(t, "security") == Health.NA, security.mark(t).faded) }
        assertTrue("some feature is n/a under security", tiles.any { security.mark(it).faded })
        val general = today("general")
        assertEquals(133, tiles.size)
        tiles.forEach { assertFalse(it.id, general.mark(it).faded) }
    }

    @Test
    fun thePaperRedrawsPerCrossedFeatureNeverPerFrame() {
        val keys = (0..160).map { paperKey(site, it / 160f) }.toSet()
        val sweeps = site.plan.tiles.map { site.feature(it.id)!!.sweepAt }.toSet()
        assertTrue("${keys.size} keys over ${sweeps.size} sweep positions", keys.size <= sweeps.size + 1)
        assertTrue("the key follows the scan", keys.size > 1)
    }

    // ---- The paper draws from the same model (critic's revision) --------------------------------------------------

    @Test
    fun thePaperDrawsAFlaggedFeatureAtItsRollout() {
        // The sample has no feature at 30 %; set one, so a fixed half (the paper's old drawing) cannot pass.
        val id = withStage(FeatureStage.FLAGGED).first().id
        val baked = bundle.baked.copy(features = bundle.baked.features + (id to bundle.baked.features.getValue(id).copy(rollout = 30)))
        val s30 = Site(KettleBundle(bundle.plan, bundle.scan, bundle.morning, baked))
        val m = paperMarks(s30, Paper.State("general", null, null, emptyMap(), null)).getValue(id)
        assertEquals(Fill.PARTIAL, m.fill)
        assertEquals(0.30f, m.share, 1e-6f)
    }

    @Test
    fun thePaperFillsALiveFeature() {
        val marks = paperMarks(site, Paper.State("general", null, null, emptyMap(), null))
        assertEquals("one mark per tile", tiles.map { it.id }.toSet(), marks.keys)
        withStage(FeatureStage.LIVE).forEach { assertEquals(it.id, Fill.SOLID, marks.getValue(it.id).fill) }
    }

    @Test
    fun thePaperHonoursTheScanAndCompareItIsGiven() {
        val ahead = paperMarks(site, Paper.State("security", null, null, emptyMap(), null, revealed = 0f))
        assertTrue("nothing reads before the scan", ahead.values.all { it.health == Health.UNMEASURED })
        val since = site.snapshots.last().since["security"]!!
        val compared = paperMarks(site, Paper.State("security", null, null, emptyMap(), null, since = since))
        since.better.forEach { assertEquals(it, 1, compared.getValue(it).change) }
        since.worse.forEach { assertEquals(it, -1, compared.getValue(it).change) }
        val defaults = paperMarks(site, Paper.State("security", null, null, emptyMap(), null))
        tiles.forEach { t -> assertEquals("by default the paper reads today, whole", site.health(t, "security", null), defaults.getValue(t.id).health) }
    }

    @Test
    fun thePaperMarksWhatAPreviewedApprovalClears() {
        val feature = site.ledger.first { it.id == "kf-053" }.feature
        val plain = paperMarks(site, Paper.State("security", null, null, emptyMap(), null))
        val previewed = paperMarks(site, Paper.State("security", null, null, emptyMap(), null, preview = "kf-053"))
        assertEquals("no preview, no change", 0, plain.getValue(feature).change)
        assertEquals("the previewed approval marks its feature better", 1, previewed.getValue(feature).change)
    }

    @Test
    fun aCellStandsAtItsReadingAndAPreviewGhostsOnlyWhatItClears() {
        val feature = site.ledger.first { it.id == "kf-053" }.feature
        val tile = site.tile(feature)!!
        val plain = today("security")
        assertEquals("a cell stands at its reading", site.health(tile, "security"), plain.cell(tile).level)
        assertFalse("no preview, no ghost", plain.cell(tile).ghost)
        val previewed = Look(site, "security", null, 1f, null, emptyMap(), "kf-053")
        assertTrue("the previewed approval ghosts its feature", previewed.cell(tile).ghost)
        tiles.filter { it.id != feature }.forEach { assertFalse("${it.id} has no ghost", previewed.cell(it).ghost) }
        val approved = Look(site, "security", null, 1f, null, mapOf("kf-053" to io.github.xkazm04.dp.model.Verdict.APPROVED))
        assertEquals("an approval it cleared stands good", Health.GOOD, approved.cell(tile).level)
        assertFalse("and no longer ghosts", approved.cell(tile).ghost)
        assertEquals("before the scan reads it, a cell lies flat", Health.UNMEASURED, today("security", revealed = 0f).cell(tile).level)
    }

    @Test
    fun everyBayStandsAsTheCommonestFixtureOfItsFeatures() {
        site.plan.bays.forEach { bay ->
            val tiles = site.tiles(bay.id)
            if (tiles.isEmpty()) return@forEach
            val glyph = site.bayGlyph(bay.id)
            assertTrue("${bay.id}'s glyph is one of its features", tiles.any { it.id == glyph })
            val counts = tiles.groupingBy { site.feature(it.id)!!.fixture }.eachCount()
            assertEquals("${bay.id} stands as its commonest kind", counts.values.max(), counts.getValue(site.feature(glyph!!)!!.fixture))
        }
    }
}
