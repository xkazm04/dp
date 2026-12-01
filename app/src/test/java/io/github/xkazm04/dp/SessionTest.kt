package io.github.xkazm04.dp

import io.github.xkazm04.dp.contract.bake.TourPlaceKind
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.Verdict
import io.github.xkazm04.dp.state.Focus
import io.github.xkazm04.dp.state.Mode
import io.github.xkazm04.dp.state.Mood
import io.github.xkazm04.dp.state.ScanPlayback
import io.github.xkazm04.dp.state.Session
import io.github.xkazm04.dp.state.Time
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The session state machine under BlueprintStore: pure transitions over the bundled sample. */
class SessionTest {
    private val site = Site(BundleContractTest.loadKettle())

    @Test
    fun nightDuringTheTourEndsTheTour() {
        val s = Session().startTour(site).startNight(site)
        assertEquals("one replay at a time; the newest wins", Mode.Night(0), s.mode)
        assertNull("the tour step is gone", s.tour)
        assertEquals(0, s.night)
    }

    @Test
    fun tourDuringTheNightEndsTheNight() {
        val s = Session().startNight(site).startTour(site)
        assertEquals(Mode.Tour(0), s.mode)
        assertNull("the night is over", s.night)
        assertTrue(s.mode !is Mode.Night)
    }

    @Test
    fun aScanReturnsThePastToToday() {
        val past = site.snapshots.last().id
        val s = Session(time = Time.Past(past)).startScan(site)
        assertEquals("a scan replays today", Time.Today, s.time)
        assertNull(s.at)
        assertEquals(Mode.Scan(0f, "general"), s.mode)
        assertTrue(s.scan.running)
        val back = s.scanTick(site, 0.5f).setAt(site, past)
        assertEquals("the past cuts a running scan short", Mode.Idle, back.mode)
        assertEquals(ScanPlayback(progress = 0.5f, running = false, lens = "general"), back.scan)
    }

    @Test
    fun compareHoldsOnlyWithASnapshot() {
        val id = site.snapshots.first().id
        val back = Session(time = Time.Compare(id)).setAt(site, null)
        assertEquals("today ends the compare", Time.Today, back.time)
        assertFalse(back.compare)
        val today = Session(time = Time.Today).setCompare(true)
        assertEquals("compare needs a snapshot", Time.Today, today.time)
        assertFalse(today.compare)
        val on = Session().setAt(site, id).setCompare(true)
        assertEquals(Time.Compare(id), on.time)
        assertEquals(id, on.at)
        assertTrue(on.compare)
        assertEquals("compare off keeps the snapshot", Time.Past(id), on.setCompare(false).time)
    }

    @Test
    fun aVerdictIsOneTransition() {
        fun card(p: String) = site.decisionCards.first { it.decision!!.proposal == p }
        val s = Session()
            .decide(site, card("kf-020"), Verdict.DEFERRED)
            .decide(site, card("kf-053"), Verdict.DEFERRED)
            .decide(site, card("kf-020"), Verdict.APPROVED)
        assertEquals(Verdict.APPROVED, s.decided["kf-020"])
        assertEquals(listOf("kf-053"), s.deferred)
        assertEquals(listOf(card("kf-024"), card("kf-053")), site.queue(s.decided, s.deferred))
    }

    @Test
    fun theTourFocusesItsFeatureAndEndsIdle() {
        val i = site.tour.indexOfFirst { it.place.kind == TourPlaceKind.FEATURE }
        assertTrue("the sample tour visits a feature", i >= 0)
        var s = Session().startTour(site)
        repeat(i) { s = s.tourStep(site, 1) }
        val step = site.tour[i]
        assertEquals(Mode.Tour(i), s.mode)
        assertEquals(step.place.id, s.focus?.tileId)
        assertEquals(step.lens, s.lens)
        repeat(site.tour.size - 1 - i) { s = s.tourStep(site, 1) }
        assertEquals(Mode.Tour(site.tour.size - 1), s.mode)
        s = s.tourStep(site, 1)
        assertEquals(Mode.Idle, s.mode)
        assertEquals(Mood.IDLE, s.glim.mood)
    }

    @Test
    fun upClimbsOneLevelAtATime() {
        val f = Session(focus = Focus("w", "r", "t"))
        assertEquals(Focus("w", "r"), f.up().focus)
        assertEquals(Focus("w"), f.up().up().focus)
        assertNull(f.up().up().up().focus)
        assertNull(Session().up().focus)
    }

    @Test
    fun aFinishedScanKeepsItsPinsThroughTheNextReplay() {
        val done = Session().startScan(site).scanTick(site, 0.5f).scanTick(site, 1f)
        assertEquals("a finished scan leaves the mode", Mode.Idle, done.mode)
        val finished = ScanPlayback(progress = 1f, running = false, lens = "general")
        assertEquals(finished, done.scan)
        assertTrue("the findings pins stay", done.scan.started)
        assertEquals("a night does not clear the scan", finished, done.startNight(site).scan)
        assertEquals("a tour does not clear the scan", finished, done.startTour(site).scan)
        assertEquals(finished, done.startNight(site).nightTick(site).stopNight().scan)
        assertEquals(finished, done.startTour(site).endTour().scan)
    }

    @Test
    fun aScanCutShortKeepsWhatItSwept() {
        val cut = Session().startScan(site).scanTick(site, 0.5f).startNight(site)
        assertEquals(Mode.Night(0), cut.mode)
        assertEquals(ScanPlayback(progress = 0.5f, running = false, lens = "general"), cut.scan)
        assertEquals("a stale tick after the cut changes nothing", cut, cut.scanTick(site, 0.6f))
    }

    @Test
    fun theScanNamesEachBadFeatureAsTheLineReachesIt() {
        val lens = "security"
        val bad = site.replay(lens).filter { site.reading(it, lens)?.health?.name == "BAD" }
        assertTrue(bad.isNotEmpty())
        var s = Session(lens = lens).startScan(site)
        val said = mutableListOf<String>()
        for (i in 1..160) {
            val before = s.glim
            s = s.scanTick(site, i / 160f)
            if (s.glim != before) said += s.glim.text
        }
        bad.forEach { id -> assertTrue("$id is named", said.any { it.startsWith("${site.tile(id)?.name}:") }) }
        assertEquals(Mode.Idle, s.mode)
        assertNotEquals(Mood.ALERT, s.glim.mood)
    }

    @Test
    fun theNightRunsToItsEndAndSumsUp() {
        var s = Session().startNight(site)
        repeat(site.night.size - 1) { s = s.nightTick(site) }
        assertEquals(Mode.Night(site.night.size - 1), s.mode)
        s = s.nightTick(site)
        assertEquals(Mode.Idle, s.mode)
        assertTrue(s.glim.text.startsWith("That was the night"))
    }
}
