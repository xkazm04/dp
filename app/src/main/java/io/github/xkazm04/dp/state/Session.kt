package io.github.xkazm04.dp.state

import io.github.xkazm04.dp.contract.bake.NightEventKind
import io.github.xkazm04.dp.contract.bake.ReadingHealth
import io.github.xkazm04.dp.contract.bake.TourPlaceKind
import io.github.xkazm04.dp.contract.morning.MorningCard
import io.github.xkazm04.dp.model.Site
import io.github.xkazm04.dp.model.Verdict

/** What replays: nothing, the tour, the swarm's night or the scan. One at a time; starting one ends the others. */
sealed interface Mode {
    data object Idle : Mode
    data class Tour(val step: Int) : Mode
    data class Night(val event: Int) : Mode
    data class Scan(val progress: Float, val lens: String) : Mode
}

/** What the readings are as of: today, a past snapshot, or today compared with a past snapshot as its baseline. */
sealed interface Time {
    data object Today : Time
    data class Past(val id: String) : Time
    data class Compare(val id: String) : Time
}

/**
 * One session on the site, as one value. Every transition is pure: it takes the [Site] it needs and returns the next
 * session, with no coroutines and no Android. These are interaction states only; every health and trouble answer still
 * comes from the Site and the bake.
 */
data class Session(
    val lens: String = "general",
    val focus: Focus? = null,
    val decided: Map<String, Verdict> = emptyMap(),
    /** Deferred proposals, in the order they were deferred: the back of the queue. */
    val deferred: List<String> = emptyList(),
    val mode: Mode = Mode.Idle,
    val time: Time = Time.Today,
    val glim: GlimLine = GlimLine("", Mood.IDLE),
    val standup: Int = 0,
    /** The last scan that ran, as far as it got: its findings pins stay after it, whatever replays next. */
    val scanned: ScanPlayback = ScanPlayback(),
    /** A decision whose approval the plan previews, before any verdict: the proposal, or null. */
    val preview: String? = null,
) {
    /** The scan on show: the one running, or else the last one that ran. */
    val scan: ScanPlayback get() = (mode as? Mode.Scan)?.let { ScanPlayback(it.progress, running = true, lens = it.lens) } ?: scanned

    /** The tour step on show, or null when no tour runs. */
    val tour: Int? get() = (mode as? Mode.Tour)?.step

    /** The event of the night on show, or null. */
    val night: Int? get() = (mode as? Mode.Night)?.event

    /** The past snapshot chosen, by id, or null for today. */
    val at: String? get() = when (val t = time) {
        Time.Today -> null
        is Time.Past -> t.id
        is Time.Compare -> t.id
    }

    val compare: Boolean get() = time is Time.Compare

    fun say(text: String, mood: Mood = Mood.SPEAKING): Session =
        if (text.isBlank()) this else copy(glim = GlimLine(text, mood, glim.seq + 1))

    // ---- Lens and place ----------------------------------------------------------------------------------------------

    fun setLens(site: Site, id: String): Session =
        copy(lens = id).let { n -> (site.snapshot(at)?.say?.get(id) ?: site.glim.lens[id])?.let { n.say(it) } ?: n }

    fun focusSite(): Session = copy(focus = null)

    fun focusWing(wingId: String): Session = copy(focus = Focus(wingId))

    fun focusRoom(site: Site, roomId: String?): Session {
        val wing = roomId?.let { site.wingOfRoom(it) }
        return copy(focus = if (roomId == null || wing == null) null else Focus(wing, roomId))
    }

    fun focusTile(site: Site, tileId: String): Session {
        val room = site.roomOfTile(tileId) ?: return this
        val wing = site.wingOfRoom(room) ?: return this
        return copy(focus = Focus(wing, room, tileId))
    }

    /** One level up: feature to room, room to wing, wing to the whole site. */
    fun up(): Session = copy(focus = focus?.let { f ->
        when {
            f.tileId != null -> f.copy(tileId = null)
            f.roomId != null -> Focus(f.wingId)
            else -> null
        }
    })

    /** Walks to the next feature in trouble under the lens, and has Glim say why it is there. */
    fun nextInTrouble(site: Site): Session {
        val next = site.nextInTrouble(lens, focus?.tileId, decided)
            ?: return say("Nothing is left in trouble under ${site.lens(lens).name}.")
        val r = site.reading(next, lens)
        val where = site.roomOfTile(next)?.let { site.room(it)?.name }
        return focusTile(site, next).say(
            listOfNotNull(site.tile(next)?.name, where).joinToString(", ") + ": " + (r?.why ?: "in trouble") + ".",
            if (r?.health == ReadingHealth.BAD) Mood.ALERT else Mood.SPEAKING,
        )
    }

    // ---- Time --------------------------------------------------------------------------------------------------------

    /**
     * Goes back to a past snapshot, or to today with null (which ends a compare). Glim says what read then. A scan
     * replays today, so going back to the past cuts a running scan short.
     */
    fun setAt(site: Site, id: String?): Session {
        val t = when {
            id == null -> Time.Today
            time is Time.Compare -> Time.Compare(id)
            else -> Time.Past(id)
        }
        val next = (if (t is Time.Past && mode is Mode.Scan) quiet() else this).copy(time = t)
        val snap = site.snapshot(id)
        return next.say(snap?.say?.get(lens) ?: "Today. ${site.glim.lens[lens].orEmpty()}")
    }

    /** Compare holds only with a snapshot chosen; turning it off keeps that snapshot on show. */
    fun setCompare(on: Boolean): Session = copy(time = when (val t = time) {
        Time.Today -> Time.Today
        is Time.Past -> if (on) Time.Compare(t.id) else t
        is Time.Compare -> if (on) t else Time.Past(t.id)
    })

    // ---- Decisions ---------------------------------------------------------------------------------------------------

    /**
     * Shows on the plan what approving [proposal] would change, and focuses its place, without deciding anything; null
     * ends the preview. A proposal no decision card holds previews nothing.
     */
    fun preview(site: Site, proposal: String?): Session {
        if (proposal == null) return copy(preview = null)
        val card = site.decisionCards.firstOrNull { it.decision?.proposal == proposal } ?: return copy(preview = null)
        return copy(preview = proposal).placeOf(site, card)
    }

    /** Focuses the place a card is about: its feature, or else its room. */
    private fun placeOf(site: Site, card: MorningCard): Session =
        site.featureOfCard(card)?.let { focusTile(site, it) } ?: site.roomOfCard(card)?.let { focusRoom(site, it) } ?: this

    /**
     * One verdict, one transition: the decision, its place in the queue, the focus on its place, and Glim's line. A
     * verdict ends any preview.
     */
    fun decide(site: Site, card: MorningCard, verdict: Verdict): Session {
        val proposal = card.decision?.proposal ?: return this
        val next = copy(
            decided = decided + (proposal to verdict),
            deferred = if (verdict == Verdict.DEFERRED) deferred - proposal + proposal else deferred - proposal,
            preview = null,
        ).placeOf(site, card)
        val lines = site.glim.decide[proposal] ?: return next
        return next.say(when (verdict) {
            Verdict.APPROVED -> lines.approve
            Verdict.DECLINED -> lines.decline
            Verdict.DEFERRED -> lines.defer
            Verdict.HELD -> lines.hold
        })
    }

    // ---- Replays: one at a time --------------------------------------------------------------------------------------

    /** Ends whatever replays. A scan cut short keeps what it swept, so its pins stay. */
    private fun quiet(): Session = when (val m = mode) {
        is Mode.Scan -> copy(mode = Mode.Idle, scanned = ScanPlayback(m.progress, running = false, lens = m.lens))
        else -> copy(mode = Mode.Idle)
    }

    /**
     * Starts the sample scan under the lens. A scan replays today, so it brings the sheet back to today; the line starts
     * at 0 and [scanTick] moves it.
     */
    fun startScan(site: Site): Session {
        val start = quiet().copy(mode = Mode.Scan(0f, lens), time = Time.Today)
        return (site.glim.scan[lens]?.let { start.say(it.start, Mood.SCANNING) } ?: start).nameSwept(site, lens, -1f, 0f)
    }

    /** Moves the scan line to [progress]; Glim names each bad feature it reaches. At 1 the scan is done. */
    fun scanTick(site: Site, progress: Float): Session {
        val m = mode as? Mode.Scan ?: return this
        val p = progress.coerceIn(0f, 1f)
        val moved = copy(mode = Mode.Scan(p, m.lens)).nameSwept(site, m.lens, m.progress, p)
        if (p < 1f) return moved
        val done = moved.copy(mode = Mode.Idle, scanned = ScanPlayback(1f, running = false, lens = m.lens))
        return site.glim.scan[m.lens]?.let { done.say(it.done) } ?: done
    }

    /** Names, in the scan's order, the bad features the line reached past [from] up to [to], skipping what was cleared. */
    private fun nameSwept(site: Site, lens: String, from: Float, to: Float): Session =
        site.replay(lens)
            .filter { site.reading(it, lens)?.health == ReadingHealth.BAD && !site.cleared(it, lens, decided) }
            .filter { site.swept(it, to) && (from < 0f || !site.swept(it, from)) }
            .fold(this) { s, id -> s.say("${site.tile(id)?.name}: ${site.reading(id, lens)?.why}.", Mood.ALERT) }

    /** Starts the swarm's night at its first event. */
    fun startNight(site: Site): Session = if (site.night.isEmpty()) this else quiet().showNight(site, 0)

    /** Moves the night on one event; after the last one, Glim sums the night up. */
    fun nightTick(site: Site): Session {
        val i = night ?: return this
        if (i + 1 < site.night.size) return showNight(site, i + 1)
        val n = { k: NightEventKind -> site.night.count { it.kind == k } }
        return copy(mode = Mode.Idle)
            .say("That was the night: ${n(NightEventKind.RUN)} runs, ${n(NightEventKind.COMMIT)} commits, ${n(NightEventKind.FAIL)} failed checks.")
    }

    fun stopNight(): Session = if (mode is Mode.Night) copy(mode = Mode.Idle) else this

    /** Each night event it can place focuses its feature, and Glim says it. */
    private fun showNight(site: Site, i: Int): Session {
        val e = site.night[i]
        val placed = copy(mode = Mode.Night(i)).let { s -> e.feature?.let { s.focusTile(site, it) } ?: s }
        return placed.say(e.say, when (e.kind) {
            NightEventKind.FAIL -> Mood.ALERT
            NightEventKind.RUN, NightEventKind.MEASURE -> Mood.SCANNING
            else -> Mood.SPEAKING
        })
    }

    fun startTour(site: Site): Session = if (site.tour.isEmpty()) this else quiet().showTour(site, 0)

    fun tourStep(site: Site, delta: Int): Session {
        val i = tour ?: return this
        return if (i + delta in site.tour.indices) showTour(site, i + delta) else endTour()
    }

    fun endTour(): Session = if (mode !is Mode.Tour) this else
        copy(mode = Mode.Idle).say("That is the tour. Tap anything; the tour is under Tour when you want it again.", Mood.IDLE)

    private fun showTour(site: Site, i: Int): Session {
        val step = site.tour[i]
        val at = copy(mode = Mode.Tour(i), lens = step.lens)
        val placed = when (step.place.kind) {
            TourPlaceKind.SITE -> at.focusSite()
            TourPlaceKind.WING -> step.place.id?.let { at.focusWing(it) } ?: at
            TourPlaceKind.ROOM -> at.focusRoom(site, step.place.id)
            TourPlaceKind.FEATURE -> step.place.id?.let { at.focusTile(site, it) } ?: at
        }
        return placed.say(step.say)
    }

    // ---- Stand-up ----------------------------------------------------------------------------------------------------

    fun standupStep(delta: Int, count: Int): Session = copy(standup = (standup + delta).coerceIn(0, (count - 1).coerceAtLeast(0)))

    fun standupReset(): Session = copy(standup = 0)

    companion object {
        /** A fresh session on [site]: General lens, the whole site, today, nothing replaying. */
        fun start(site: Site?): Session = Session(glim = GlimLine(site?.glim?.lens?.get("general").orEmpty(), Mood.IDLE))
    }
}
