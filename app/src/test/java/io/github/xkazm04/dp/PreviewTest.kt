package io.github.xkazm04.dp

import io.github.xkazm04.dp.model.Look
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.state.Session
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The verdict preview: what Approve would change, counted before you press it. Every figure is the baked trouble lists
 * less the baked clearances, counted for today's decisions and again with the candidate approved; nothing is re-derived.
 */
class PreviewTest {
    private val site = Site(BundleContractTest.loadKettle())
    private fun siteTrouble(lens: String, decided: Map<String, Verdict>) = site.rooms.sumOf { site.trouble(it.id, lens, decided) }
    private fun card(proposal: String) = site.decisionCards.first { it.decision!!.proposal == proposal }

    @Test
    fun approvingPayoutReconciliationClearsGeneralAndSecurityInPayments() {
        val i = checkNotNull(site.impact("kf-053", emptyMap()))
        assertEquals("payout-reconciliation", i.feature)
        assertEquals(listOf("general", "security"), i.clears)
        val row = i.rows.single { it.room == "payments" && it.lens == "security" }
        assertEquals(site.trouble("payments", "security", emptyMap()), row.before)
        assertEquals(row.before - 1, row.after)
    }

    @Test
    fun bankDebitDropsUnderGeneralOnlyAndStaysInTroubleUnderFourLenses() {
        val i = checkNotNull(site.impact("kf-020", emptyMap()))
        assertEquals(listOf("general"), i.rows.map { it.lens }.distinct())
        val row = i.rows.single()
        assertEquals("payments", row.room)
        assertEquals(row.before - 1, row.after)
        assertEquals(listOf("development", "security", "quality", "performance"), i.stillIn)
    }

    @Test
    fun anApprovalAlreadyMadeHasNothingMoreToPreview() {
        val i = checkNotNull(site.impact("kf-053", mapOf("kf-053" to Verdict.APPROVED)))
        assertTrue(i.rows.isEmpty())
    }

    /** Critic's revision: kf-006 already cleared Bank debit under General, so kf-020 must not count it twice. */
    @Test
    fun aFeatureAnEarlierApprovalClearedIsNotCountedTwice() {
        val decided = mapOf("kf-006" to Verdict.APPROVED)
        val i = checkNotNull(site.impact("kf-020", decided))
        assertTrue("no general row for payments", i.rows.none { it.room == "payments" && it.lens == "general" })
        assertTrue("nothing moves at all", i.rows.isEmpty())
        assertEquals(siteTrouble("general", decided), i.siteBefore["general"])
        assertEquals(i.siteBefore["general"], i.siteAfter["general"])
    }

    @Test
    fun theSiteTotalDropsByOneUnderGeneralForMagicLinkLogin() {
        val i = checkNotNull(site.impact("kf-024", emptyMap()))
        assertEquals(siteTrouble("general", emptyMap()), i.siteBefore["general"])
        assertEquals(i.siteBefore["general"]!! - 1, i.siteAfter["general"])
    }

    @Test
    fun theImpactNamesWhatNeedsTheFeature() {
        assertEquals(listOf("accounting-sync"), checkNotNull(site.impact("kf-053", emptyMap())).neededBy)
    }

    @Test
    fun previewingCountsTheCandidateWithoutWritingIt() {
        val decided = emptyMap<String, Verdict>()
        val previewed = site.previewing(decided, "kf-053")
        assertEquals(site.trouble("payments", "security", decided) - 1, site.trouble("payments", "security", previewed))
        assertTrue("the decided map handed in is unchanged", decided.isEmpty())
    }

    @Test
    fun theSessionPreviewFocusesTheFeatureAndDecidingEndsIt() {
        val s = Session().preview(site, "kf-053")
        assertEquals("kf-053", s.preview)
        assertEquals(emptyMap<String, Verdict>(), s.decided)
        assertEquals("payout-reconciliation", s.focus?.tileId)
        val d = s.decide(site, card("kf-053"), Verdict.DECLINED)
        assertNull(d.preview)
        assertNull("turning it off leaves nothing previewed", s.preview(site, null).preview)
    }

    @Test
    fun theStorePreviewsAndAVerdictClearsIt() {
        BlueprintStore.reset(site)
        BlueprintStore.preview("kf-053")
        assertEquals("kf-053", BlueprintStore.preview.value)
        assertEquals(emptyMap<String, Verdict>(), BlueprintStore.decided.value)
        assertEquals("payout-reconciliation", BlueprintStore.focus.value?.tileId)
        BlueprintStore.decide(card("kf-053"), Verdict.DECLINED)
        assertNull(BlueprintStore.preview.value)
        assertEquals(mapOf("kf-053" to Verdict.DECLINED), BlueprintStore.decided.value)
    }

    @Test
    fun thePlanUnderAPreviewCountsTheAfterStateAndMarksTheClearedFeature() {
        val tile = site.tile("payout-reconciliation")!!
        val plain = Look(site, "security", null, 1f, null, decided = emptyMap())
        val look = Look(site, "security", null, 1f, null, decided = emptyMap(), preview = "kf-053")
        assertEquals(0, plain.mark(tile).change)
        assertEquals("the cleared feature carries the better chevron", 1, look.mark(tile).change)
        assertEquals(site.trouble("payments", "security", emptyMap()), look.troubleBefore("payments"))
        assertEquals(look.troubleBefore("payments")!! - 1, look.trouble("payments"))
        assertNull("no preview, no before", plain.troubleBefore("payments"))
        // A preview never draws over the past: a past snapshot shows as it was.
        val past = Look(site, "security", site.snapshots.last(), 1f, null, decided = emptyMap(), preview = "kf-053")
        assertEquals(0, past.mark(tile).change)
        assertNull(past.troubleBefore("payments"))
    }
}
